package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.model.GalleryMediaKind
import com.example.model.GalleryPhotoSendMode
import com.example.model.GeneratedPoster
import com.example.model.McqItem
import com.example.model.NoticeDraft
import com.example.model.SelectedGalleryMedia
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class TelegramApiException(
    message: String,
    val httpStatus: Int,
    val telegramErrorCode: Int? = null,
    val rawDescription: String = "",
    val migrateToChatId: Long? = null,
    val retryAfterSeconds: Int? = null,
    val isFatalChatOrAuthError: Boolean = false,
    val isEntityParseError: Boolean = false
) : IllegalStateException(message)

private const val TAG = "TelegramRepo"
private const val TELEGRAM_BASE_URL = "https://api.telegram.org/"

data class TelegramChannelStatus(
    val botUsername: String?,
    val chatId: String,
    val chatTitle: String?,
    val chatType: String?,
    val membershipStatus: String
)

data class DiscoveredTelegramGroup(
    val chatId: String,
    val groupName: String,
    val chatType: String,
    val rawStatus: String,
    val membershipStatusLabel: String,
    val isActiveMember: Boolean
)

data class PublishedPollResult(
    val messageId: Long,
    val pollId: String
)

data class PollAnswerBatch(
    val answers: List<TelegramPollAnswer>,
    val nextOffset: Long?,
    val rawUpdateCount: Int
)

data class PublishedNoticeResult(
    val messageId: Long,
    val sentAsPhoto: Boolean,
    val followUpSent: Boolean = false
)

data class PublishedMediaResult(
    val messageId: Long,
    val kind: GalleryMediaKind,
    val sentAsDocument: Boolean = false
)

class TelegramRepository {

    @Volatile
    private var activeBaseUrl: String = TelegramConfig.DEFAULT_API_HOST

    fun updateBaseUrl(rawBaseUrl: String) {
        activeBaseUrl = TelegramConfig.normalizeBaseUrl(rawBaseUrl)
            .getOrDefault(TelegramConfig.DEFAULT_API_HOST)
    }

    private fun endpoint(method: String): String =
        TelegramConfig.buildEndpointUrl(method, customBaseUrl = activeBaseUrl)

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val errorResponseAdapter = moshi.adapter<TelegramResponse<Any>>(
        Types.newParameterizedType(TelegramResponse::class.java, Any::class.java)
    )

    @Volatile
    private var cachedBotUsername: String? = null

    @Volatile
    private var cachedBotKey: String = ""

    private fun currentBotCacheKey(): String =
        "${activeBaseUrl}|${TelegramConfig.botToken().hashCode()}"

    private fun getCachedBotUsername(): String? =
        if (cachedBotKey == currentBotCacheKey()) cachedBotUsername else null

    private fun cacheBotUsername(username: String?) {
        val clean = username?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() } ?: return
        cachedBotKey = currentBotCacheKey()
        cachedBotUsername = clean
    }

    /**
     * Fast persistent keep-alive client for JSON API calls (sendMessage, sendPoll, getChat, etc.).
     * NO disk cache and NO HTTP body/URL logger so tokens and content are never cached or logged.
     */
    private val fastOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(null)
        .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    /**
     * Pre-warms DNS and TLS connection to the configured Telegram Bot API host in the background
     * so first sendMessage/sendPoll skips cold-start handshake latency.
     */
    fun prewarmConnection() {
        val request = okhttp3.Request.Builder()
            .url(activeBaseUrl)
            .head()
            .build()
        fastOkHttpClient.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) = Unit
            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                response.close()
            }
        })
    }

    /**
     * Extended-timeout streaming client exclusively for large multipart photo/video/document uploads.
     * Supports up to 300 MB videos on Local Bot API servers.
     */
    private val mediaOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(null)
        .connectionPool(ConnectionPool(4, 5, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(600, TimeUnit.SECONDS)
        .build()

    private val api: TelegramApiService = Retrofit.Builder()
        .baseUrl(TELEGRAM_BASE_URL)
        .client(fastOkHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(TelegramApiService::class.java)

    private val mediaApi: TelegramApiService = Retrofit.Builder()
        .baseUrl(TELEGRAM_BASE_URL)
        .client(mediaOkHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(TelegramApiService::class.java)

    /**
     * Pure read-only Telegram Group Discovery using getMe, getUpdates, getChat, and getChatMember.
     * Never sends, edits, or deletes any Telegram messages or polls.
     */
    suspend fun discoverBotGroups(): Result<List<DiscoveredTelegramGroup>> =
        withContext(Dispatchers.IO) {
            val tokenError = TelegramConfig.botTokenValidationError()
            if (tokenError != null) {
                return@withContext Result.failure(IllegalStateException(tokenError))
            }

            try {
                val meResp = api.getMe(endpoint("getMe"))
                val botUser = parseTelegramResponse(meResp, "Bot identification").getOrElse {
                    return@withContext Result.failure(it)
                }
                cacheBotUsername(botUser.username)

                val updatesResp = api.getUpdates(
                    url = endpoint("getUpdates"),
                    request = GetUpdatesRequest(limit = 100, timeout = 0)
                )
                val updates = parseTelegramResponse(updatesResp, "Group discovery").getOrElse {
                    return@withContext Result.failure(it)
                }

                val candidateChats = linkedMapOf<Long, Pair<TelegramChatInfo, String?>>()
                for (update in updates) {
                    val candidates = listOfNotNull(
                        update.myChatMember?.chat?.let { chat ->
                            chat to update.myChatMember.newChatMember?.status
                        },
                        update.message?.chat?.let { it to null },
                        update.editedMessage?.chat?.let { it to null },
                        update.channelPost?.chat?.let { it to null },
                        update.chatMember?.chat?.let { chat ->
                            chat to update.chatMember.newChatMember?.status
                        }
                    )
                    for ((chat, observedStatus) in candidates) {
                        val type = chat.type.orEmpty().lowercase()
                        if (type in GROUP_CHAT_TYPES) {
                            val existing = candidateChats[chat.id]
                            val mergedStatus = observedStatus ?: existing?.second
                            candidateChats[chat.id] = chat to mergedStatus
                        }
                    }
                }

                val discoveredGroups = mutableListOf<DiscoveredTelegramGroup>()
                val getChatMemberUrl = endpoint("getChatMember")
                val getChatUrl = endpoint("getChat")

                for ((chatIdLong, pair) in candidateChats) {
                    val (initialChat, fallbackStatus) = pair
                    val chatIdStr = chatIdLong.toString()

                    val memberResp = api.getChatMember(
                        url = getChatMemberUrl,
                        request = GetChatMemberRequest(chatId = chatIdStr, userId = botUser.id)
                    )
                    val liveStatus = if (memberResp.isSuccessful && memberResp.body()?.ok == true) {
                        memberResp.body()?.result?.status.orEmpty().lowercase()
                    } else {
                        fallbackStatus.orEmpty().lowercase()
                    }

                    if (liveStatus !in ACTIVE_MEMBER_STATUSES) {
                        continue
                    }

                    val chatResp = api.getChat(getChatUrl, GetChatRequest(chatId = chatIdStr))
                    val liveChat = if (chatResp.isSuccessful && chatResp.body()?.ok == true) {
                        chatResp.body()?.result ?: initialChat
                    } else {
                        initialChat
                    }

                    val displayTitle = liveChat.title
                        ?.takeIf { it.isNotBlank() }
                        ?: liveChat.username?.let { "@$it" }
                        ?: "Group $chatIdStr"

                    discoveredGroups.add(
                        DiscoveredTelegramGroup(
                            chatId = chatIdStr,
                            groupName = displayTitle,
                            chatType = liveChat.type.orEmpty().ifBlank { "group" },
                            rawStatus = liveStatus,
                            membershipStatusLabel = formatMembershipStatus(liveStatus),
                            isActiveMember = true
                        )
                    )
                }

                val sorted = discoveredGroups.sortedBy { it.groupName.lowercase() }
                Log.i(TAG, "Telegram group discovery completed (${sorted.size} active group(s)).")
                Result.success(sorted)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Telegram group discovery failed: ${e.javaClass.simpleName}")
                Result.failure(
                    IllegalStateException(
                        TelegramConfig.redactSensitive(e.localizedMessage)
                            .ifBlank { "Unable to retrieve Telegram updates for group discovery." }
                    )
                )
            }
        }

    /**
     * Verifies a specific Chat ID using Telegram getChat + getChatMember without sending messages.
     * Automatically normalizes supergroup/channel IDs missing the leading minus (e.g. 100... -> -100...).
     */
    suspend fun verifyGroup(targetChatId: String): Result<TelegramChannelStatus> =
        withContext(Dispatchers.IO) {
            val tokenError = TelegramConfig.botTokenValidationError()
            if (tokenError != null) {
                return@withContext Result.failure(IllegalStateException(tokenError))
            }
            val cleanChatId = TelegramConfig.normalizeAndValidateChatId(targetChatId).getOrElse {
                return@withContext Result.failure(it)
            }

            try {
                val meResp = api.getMe(endpoint("getMe"))
                val botUser = parseTelegramResponse(meResp, "Bot verification").getOrElse {
                    return@withContext Result.failure(it)
                }
                cacheBotUsername(botUser.username)

                val chatResp = api.getChat(
                    url = endpoint("getChat"),
                    request = GetChatRequest(chatId = cleanChatId)
                )
                val chatInfo = parseTelegramResponse(
                    response = chatResp,
                    operation = "Group verification",
                    botUsernameHint = botUser.username
                ).getOrElse {
                    return@withContext Result.failure(it)
                }

                val memberResp = api.getChatMember(
                    url = endpoint("getChatMember"),
                    request = GetChatMemberRequest(
                        chatId = chatInfo.id.toString(),
                        userId = botUser.id
                    )
                )
                val rawMemberStatus = if (memberResp.isSuccessful && memberResp.body()?.ok == true) {
                    memberResp.body()?.result?.status.orEmpty().lowercase()
                } else {
                    "member"
                }

                Log.i(TAG, "Telegram bot and target group verified via getChat.")
                Result.success(
                    TelegramChannelStatus(
                        botUsername = botUser.username,
                        chatId = chatInfo.id.toString(),
                        chatTitle = chatInfo.title ?: chatInfo.username?.let { "@$it" },
                        chatType = chatInfo.type,
                        membershipStatus = formatMembershipStatus(rawMemberStatus)
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Telegram group verification failed: ${e.javaClass.simpleName}")
                Result.failure(
                    IllegalStateException(
                        TelegramConfig.redactSensitive(e.localizedMessage)
                            .ifBlank { "Unable to reach Telegram API." }
                    )
                )
            }
        }

    suspend fun publishNotice(
        targetChatId: String,
        notice: NoticeDraft,
        onChatMigrated: ((String) -> Unit)? = null
    ): Result<Long> = withContext(Dispatchers.IO) {
        val tokenError = TelegramConfig.botTokenValidationError()
        if (tokenError != null) {
            return@withContext Result.failure(IllegalStateException(tokenError))
        }
        var activeChatId = TelegramConfig.normalizeAndValidateChatId(targetChatId).getOrElse {
            return@withContext Result.failure(it)
        }

        val text = notice.toTelegramMessageText().trim()
        if (text.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Notice message text cannot be empty."))
        }
        val chunks = TelegramMessageFormatter.splitPlainTextChunks(text)
        var firstMessageId = 0L

        for ((idx, chunkText) in chunks.withIndex()) {
            if (idx > 0) kotlinx.coroutines.delay(300L)
            val chunkRes = sendMessageWith429Retry(
                initialChatId = activeChatId,
                text = chunkText,
                parseMode = null,
                operation = if (chunks.size > 1) "Notice publish (${idx + 1}/${chunks.size})" else "Notice publish",
                onChatMigrated = { migrated ->
                    activeChatId = migrated
                    onChatMigrated?.invoke(migrated)
                }
            )
            val msgId = chunkRes.getOrElse { return@withContext Result.failure(it) }
            if (firstMessageId == 0L) firstMessageId = msgId
        }
        Log.i(TAG, "Notice published permanently to Telegram (${chunks.size} chunk(s)).")
        Result.success(firstMessageId)
    }

    /**
     * Sends plain text directly to the target Telegram group exactly as written,
     * splitting safely into <= 4,096 char chunks with automatic rate-limit and migration handling.
     */
    suspend fun publishRawTextMessage(
        targetChatId: String,
        rawText: String,
        onChatMigrated: ((String) -> Unit)? = null
    ): Result<Pair<Long, Int>> = withContext(Dispatchers.IO) {
        val tokenError = TelegramConfig.botTokenValidationError()
        if (tokenError != null) {
            return@withContext Result.failure(IllegalStateException(tokenError))
        }
        var activeChatId = TelegramConfig.normalizeAndValidateChatId(targetChatId).getOrElse {
            return@withContext Result.failure(it)
        }
        val cleanText = rawText.trim()
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Please write a message first."))
        }
        val chunks = TelegramMessageFormatter.splitPlainTextChunks(cleanText)
        var firstMessageId = 0L
        for ((idx, chunkText) in chunks.withIndex()) {
            if (idx > 0) kotlinx.coroutines.delay(300L)
            val chunkRes = sendMessageWith429Retry(
                initialChatId = activeChatId,
                text = chunkText,
                parseMode = null,
                operation = if (chunks.size > 1) "Direct message (${idx + 1}/${chunks.size})" else "Direct message",
                onChatMigrated = { migrated ->
                    activeChatId = migrated
                    onChatMigrated?.invoke(migrated)
                }
            )
            val msgId = chunkRes.getOrElse { return@withContext Result.failure(it) }
            if (firstMessageId == 0L) firstMessageId = msgId
        }
        Log.i(TAG, "Direct text message sent to Telegram (${chunks.size} chunk(s)).")
        Result.success(firstMessageId to chunks.size)
    }

    /**
     * Publishes an approved Notice with an AI-generated poster via Telegram sendPhoto.
     * Preserves the full caption: if it fits within Telegram's 1,024-char photo caption limit,
     * sends it in one message; otherwise sends a clean header caption followed by the full notice text.
     */
    suspend fun publishNoticePhoto(
        targetChatId: String,
        notice: NoticeDraft,
        poster: GeneratedPoster
    ): Result<PublishedNoticeResult> = withContext(Dispatchers.IO) {
        val tokenError = TelegramConfig.botTokenValidationError()
        if (tokenError != null) {
            return@withContext Result.failure(IllegalStateException(tokenError))
        }
        val cleanChatId = TelegramConfig.normalizeAndValidateChatId(targetChatId).getOrElse {
            return@withContext Result.failure(it)
        }
        if (poster.imageBytes.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Generated poster image is empty."))
        }

        val fullText = notice.toTelegramMessageText()
        if (fullText.length > 4096) {
            return@withContext Result.failure(
                IllegalArgumentException(
                    "Notice exceeds Telegram's 4,096-character message limit (${fullText.length} chars)."
                )
            )
        }

        val (captionText, needsFollowUp) = notice.toTelegramPhotoCaption()
        val textPlainMedia = "text/plain; charset=utf-8".toMediaType()
        val imageMedia = try {
            poster.mimeType.ifBlank { "image/jpeg" }.toMediaType()
        } catch (_: Exception) {
            "image/jpeg".toMediaType()
        }

        val chatIdPart = cleanChatId.toRequestBody(textPlainMedia)
        val captionPart = captionText.takeIf { it.isNotBlank() }?.toRequestBody(textPlainMedia)
        val photoPart = MultipartBody.Part.createFormData(
            name = "photo",
            filename = "notice_poster.${poster.fileExtension}",
            body = poster.imageBytes.toRequestBody(imageMedia)
        )

        try {
            val response = mediaApi.sendPhoto(
                url = endpoint("sendPhoto"),
                chatId = chatIdPart,
                photo = photoPart,
                caption = captionPart
            )
            val result = parseTelegramResponse(
                response = response,
                operation = "Notice photo publish",
                resolveBotUsernameOnAccessError = true
            ).getOrElse {
                return@withContext Result.failure(it)
            }

            var followUpSent = false
            if (needsFollowUp) {
                val chunks = TelegramMessageFormatter.splitPlainTextChunks(fullText)
                for ((idx, chunkText) in chunks.withIndex()) {
                    if (idx > 0) kotlinx.coroutines.delay(300L)
                    sendMessageWith429Retry(
                        initialChatId = cleanChatId,
                        text = chunkText,
                        parseMode = null,
                        operation = "Notice full-text follow-up"
                    ).getOrElse { err ->
                        return@withContext Result.failure(
                            IllegalStateException(
                                "Poster sent (Message #${result.messageId}), but full notice follow-up failed: ${err.localizedMessage}"
                            )
                        )
                    }
                }
                followUpSent = true
            }

            Log.i(TAG, "Notice poster published permanently to Telegram via sendPhoto (HTTP ${response.code()}).")
            Result.success(
                PublishedNoticeResult(
                    messageId = result.messageId,
                    sentAsPhoto = true,
                    followUpSent = followUpSent
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Notice photo publish failed: ${e.javaClass.simpleName}")
            Result.failure(
                IllegalStateException(
                    TelegramConfig.redactSensitive(e.localizedMessage)
                        .ifBlank { "Network error while publishing notice poster to Telegram." }
                )
            )
        }
    }

    /**
     * Streams a validated Gallery Photo (sendPhoto) or Video (sendVideo) directly from
     * ContentResolver to Telegram Bot API with real byte-level upload progress.
     */
    suspend fun publishGalleryMedia(
        context: Context,
        targetChatId: String,
        media: SelectedGalleryMedia,
        caption: String,
        photoSendMode: GalleryPhotoSendMode = GalleryPhotoSendMode.AUTO_COMPRESS_PHOTO,
        onProgress: (Float) -> Unit
    ): Result<PublishedMediaResult> = withContext(Dispatchers.IO) {
        val tokenError = TelegramConfig.botTokenValidationError()
        if (tokenError != null) {
            return@withContext Result.failure(IllegalStateException(tokenError))
        }
        val cleanChatId = TelegramConfig.normalizeAndValidateChatId(targetChatId).getOrElse {
            return@withContext Result.failure(it)
        }
        val cleanCaption = caption.trim()
        if (cleanCaption.length > NoticeDraft.TELEGRAM_PHOTO_CAPTION_LIMIT) {
            return@withContext Result.failure(
                IllegalArgumentException(
                    "Caption exceeds Telegram's ${NoticeDraft.TELEGRAM_PHOTO_CAPTION_LIMIT}-character limit (${cleanCaption.length} chars)."
                )
            )
        }
        if (media.sizeBytes > media.kind.maxBytes) {
            return@withContext Result.failure(
                IllegalArgumentException(
                    "${media.kind.label} exceeds app limit of ${media.kind.maxLabel} (${media.formattedSize})."
                )
            )
        }

        val isLargeVideo = media.kind == GalleryMediaKind.VIDEO &&
            media.sizeBytes > GalleryMediaKind.STANDARD_CLOUD_BOT_LIMIT_BYTES
        val isCustomServer = TelegramConfig.isCustomLocalBotApi(activeBaseUrl)
        if (isLargeVideo && !isCustomServer) {
            return@withContext Result.failure(
                IllegalArgumentException(
                    "Video is ${media.formattedSize}, which exceeds standard cloud api.telegram.org's 50 MB limit. Open Settings and set a Custom / Local Telegram Bot API Base URL to upload videos up to 300 MB."
                )
            )
        }

        val uri = Uri.parse(media.uriString)
        val textPlainMedia = "text/plain; charset=utf-8".toMediaType()
        val safeFileName = media.displayName
            .replace(Regex("""[^\w.\-]"""), "_")
            .ifBlank { "media.${media.fileExtension}" }
        val chatIdPart = cleanChatId.toRequestBody(textPlainMedia)
        val captionPart = cleanCaption.takeIf { it.isNotBlank() }?.toRequestBody(textPlainMedia)

        val shouldCompressPhoto = media.kind == GalleryMediaKind.PHOTO &&
            photoSendMode == GalleryPhotoSendMode.AUTO_COMPRESS_PHOTO &&
            media.sizeBytes > GalleryMediaKind.STANDARD_PHOTO_LIMIT_BYTES
        val shouldSendAsDocument = media.kind == GalleryMediaKind.PHOTO &&
            photoSendMode == GalleryPhotoSendMode.SEND_AS_DOCUMENT

        if (shouldSendAsDocument && media.sizeBytes > GalleryMediaKind.STANDARD_CLOUD_BOT_LIMIT_BYTES && !isCustomServer) {
            return@withContext Result.failure(
                IllegalArgumentException(
                    "Uncompressed photo (${media.formattedSize}) exceeds standard cloud api.telegram.org's 50 MB limit. Switch to 'Auto-Compress (sendPhoto)' or configure a Local Bot API Base URL in Settings."
                )
            )
        }

        try {
            val response = when {
                media.kind == GalleryMediaKind.VIDEO -> {
                    val mediaContentType = runCatching { media.mimeType.toMediaType() }
                        .getOrElse { "video/mp4".toMediaType() }
                    val streamingBody = StreamingUriRequestBody(
                        context = context,
                        uri = uri,
                        contentType = mediaContentType,
                        totalBytes = media.sizeBytes,
                        onProgress = onProgress
                    )
                    val videoPart = MultipartBody.Part.createFormData("video", safeFileName, streamingBody)
                    mediaApi.sendVideo(
                        url = endpoint("sendVideo"),
                        chatId = chatIdPart,
                        video = videoPart,
                        caption = captionPart,
                        supportsStreaming = "true".toRequestBody(textPlainMedia)
                    )
                }

                shouldSendAsDocument -> {
                    val mediaContentType = runCatching { media.mimeType.toMediaType() }
                        .getOrElse { "application/octet-stream".toMediaType() }
                    val streamingBody = StreamingUriRequestBody(
                        context = context,
                        uri = uri,
                        contentType = mediaContentType,
                        totalBytes = media.sizeBytes,
                        onProgress = onProgress
                    )
                    val docPart = MultipartBody.Part.createFormData("document", safeFileName, streamingBody)
                    mediaApi.sendDocument(
                        url = endpoint("sendDocument"),
                        chatId = chatIdPart,
                        document = docPart,
                        caption = captionPart
                    )
                }

                shouldCompressPhoto -> {
                    val compressedBytes = GalleryMediaHelper.compressPhotoInMemory(context, uri)
                        .getOrElse { return@withContext Result.failure(it) }
                    val jpegBody = StreamingByteArrayRequestBody(
                        bytes = compressedBytes,
                        contentType = "image/jpeg".toMediaType(),
                        onProgress = onProgress
                    )
                    val photoName = safeFileName.substringBeforeLast('.') + ".jpg"
                    val photoPart = MultipartBody.Part.createFormData("photo", photoName, jpegBody)
                    mediaApi.sendPhoto(
                        url = endpoint("sendPhoto"),
                        chatId = chatIdPart,
                        photo = photoPart,
                        caption = captionPart
                    )
                }

                else -> {
                    val mediaContentType = runCatching { media.mimeType.toMediaType() }
                        .getOrElse { "image/jpeg".toMediaType() }
                    val streamingBody = StreamingUriRequestBody(
                        context = context,
                        uri = uri,
                        contentType = mediaContentType,
                        totalBytes = media.sizeBytes,
                        onProgress = onProgress
                    )
                    val photoPart = MultipartBody.Part.createFormData("photo", safeFileName, streamingBody)
                    mediaApi.sendPhoto(
                        url = endpoint("sendPhoto"),
                        chatId = chatIdPart,
                        photo = photoPart,
                        caption = captionPart
                    )
                }
            }

            val opLabel = when {
                media.kind == GalleryMediaKind.VIDEO -> "Video publish"
                shouldSendAsDocument -> "Document photo publish"
                else -> "Photo publish"
            }
            val result = parseTelegramResponse(
                response = response,
                operation = opLabel,
                resolveBotUsernameOnAccessError = true
            ).getOrElse { err ->
                val raw = err.localizedMessage.orEmpty()
                val enriched = if (response.code() == 413 || raw.contains("too big", true) || raw.contains("too large", true)) {
                    "$raw Standard cloud api.telegram.org limits uploads to 50 MB (10 MB for sendPhoto). Configure a Custom / Local Bot API Base URL in Settings for larger files."
                } else {
                    raw
                }
                return@withContext Result.failure(IllegalStateException(enriched))
            }
            onProgress(1f)
            Log.i(TAG, "Gallery ${media.kind.label} published permanently to Telegram (doc=$shouldSendAsDocument, HTTP ${response.code()}).")
            Result.success(
                PublishedMediaResult(
                    messageId = result.messageId,
                    kind = media.kind,
                    sentAsDocument = shouldSendAsDocument
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gallery ${media.kind.label} publish failed: ${e.javaClass.simpleName}")
            Result.failure(
                IllegalStateException(
                    TelegramConfig.redactSensitive(e.localizedMessage)
                        .ifBlank { "Network error while uploading ${media.kind.label.lowercase()} to Telegram." }
                )
            )
        }
    }

    /**
     * Dispatches an optional server-side/cron webhook payload when a user configures
     * a backend Scheduler Webhook URL in Settings.
     */
    suspend fun dispatchScheduledWebhook(
        webhookUrl: String,
        jsonPayload: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanUrl = TelegramConfig.validateHttpUrl(webhookUrl, "Scheduler Webhook URL")
            .getOrElse { return@withContext Result.failure(it) }
        try {
            val req = Request.Builder()
                .url(cleanUrl)
                .header("Content-Type", "application/json")
                .post(jsonPayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            fastOkHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    Result.success(Unit)
                } else {
                    Result.failure(IllegalStateException("Scheduler webhook returned HTTP ${resp.code}."))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    TelegramConfig.redactSensitive(e.localizedMessage)
                        .ifBlank { "Could not reach scheduler webhook." }
                )
            )
        }
    }

    private class StreamingByteArrayRequestBody(
        private val bytes: ByteArray,
        private val contentType: MediaType,
        private val onProgress: (Float) -> Unit
    ) : RequestBody() {
        override fun contentType(): MediaType = contentType
        override fun contentLength(): Long = bytes.size.toLong()

        override fun writeTo(sink: BufferedSink) {
            val chunkSize = 16 * 1024
            var offset = 0
            var lastReported = -1
            while (offset < bytes.size) {
                val len = minOf(chunkSize, bytes.size - offset)
                sink.write(bytes, offset, len)
                offset += len
                val percent = ((offset.toFloat() / bytes.size.toFloat()) * 100f).toInt().coerceIn(0, 99)
                if (percent != lastReported) {
                    lastReported = percent
                    onProgress(percent / 100f)
                }
            }
        }
    }

    private class StreamingUriRequestBody(
        private val context: Context,
        private val uri: Uri,
        private val contentType: MediaType,
        private val totalBytes: Long,
        private val onProgress: (Float) -> Unit
    ) : RequestBody() {
        override fun contentType(): MediaType = contentType
        override fun contentLength(): Long = if (totalBytes > 0L) totalBytes else -1L

        override fun writeTo(sink: BufferedSink) {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Cannot open selected gallery file for upload.")
            inputStream.use { stream ->
                val buffer = ByteArray(16 * 1024)
                var uploaded = 0L
                var lastReported = -1
                while (true) {
                    val read = stream.read(buffer)
                    if (read == -1) break
                    sink.write(buffer, 0, read)
                    uploaded += read
                    if (totalBytes > 0L) {
                        val percent = ((uploaded.toFloat() / totalBytes.toFloat()) * 100f)
                            .toInt()
                            .coerceIn(0, 99)
                        if (percent != lastReported) {
                            lastReported = percent
                            onProgress(percent / 100f)
                        }
                    }
                }
            }
        }
    }

    /**
     * Publishes a single formatted HTML message chunk (<= 4096 chars) to Telegram.
     * Automatically falls back to plain text if Telegram rejects HTML entities,
     * and auto-retries up to 2 times on HTTP 429 respecting Telegram's retry_after parameter.
     */
    suspend fun publishFormattedMessageChunk(
        targetChatId: String,
        chunk: FormattedMessageChunk,
        onChatMigrated: ((String) -> Unit)? = null
    ): Result<Long> = withContext(Dispatchers.IO) {
        val tokenError = TelegramConfig.botTokenValidationError()
        if (tokenError != null) {
            return@withContext Result.failure(IllegalStateException(tokenError))
        }
        var activeChatId = TelegramConfig.normalizeAndValidateChatId(targetChatId).getOrElse {
            return@withContext Result.failure(it)
        }
        val htmlBody = chunk.htmlText.trim().take(TelegramMessageFormatter.TELEGRAM_MESSAGE_LIMIT)
        val plainBody = chunk.plainText.trim().take(TelegramMessageFormatter.TELEGRAM_MESSAGE_LIMIT)
        if (plainBody.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Message content is empty."))
        }

        val sendResult = sendMessageWith429Retry(
            initialChatId = activeChatId,
            text = htmlBody,
            parseMode = "HTML",
            operation = "Formatted MCQ message publish",
            onChatMigrated = { migrated ->
                activeChatId = migrated
                onChatMigrated?.invoke(migrated)
            }
        )
        if (sendResult.isSuccess) {
            return@withContext sendResult
        }

        val ex = sendResult.exceptionOrNull()
        val isEntityError = (ex as? TelegramApiException)?.isEntityParseError == true ||
            isEntityParseFailureMessage(ex?.localizedMessage.orEmpty())
        if (isEntityError) {
            Log.w(TAG, "Telegram rejected HTML entities; falling back immediately to plain text.")
            return@withContext sendMessageWith429Retry(
                initialChatId = activeChatId,
                text = plainBody,
                parseMode = null,
                operation = "MCQ plain-text fallback publish",
                onChatMigrated = onChatMigrated
            )
        }
        sendResult
    }

    private suspend fun sendMessageWith429Retry(
        initialChatId: String,
        text: String,
        parseMode: String?,
        operation: String,
        onChatMigrated: ((String) -> Unit)? = null
    ): Result<Long> {
        var activeChatId = initialChatId
        var didMigrate = false
        var lastError: Throwable? = null
        val sendUrl = endpoint("sendMessage")

        for (attempt in 0..2) {
            try {
                val response = api.sendMessage(
                    url = sendUrl,
                    request = SendMessageRequest(
                        chatId = activeChatId,
                        text = text,
                        parseMode = parseMode,
                        disableWebPagePreview = true
                    )
                )
                if (response.code() == 429 && attempt < 2) {
                    val waitSec = extractRetryAfterSeconds(response)?.coerceIn(1, 15) ?: (2 * (attempt + 1))
                    Log.w(TAG, "Telegram HTTP 429 on $operation; waiting ${waitSec}s before retry.")
                    kotlinx.coroutines.delay(waitSec * 1000L)
                    continue
                }
                val parsed = parseTelegramResponse(
                    response = response,
                    operation = operation,
                    resolveBotUsernameOnAccessError = true
                )
                if (parsed.isSuccess) {
                    return parsed.map { it.messageId }
                }
                val apiEx = parsed.exceptionOrNull() as? TelegramApiException
                val migratedId = apiEx?.migrateToChatId?.toString()
                if (!didMigrate && !migratedId.isNullOrBlank() && migratedId != activeChatId) {
                    didMigrate = true
                    activeChatId = migratedId
                    onChatMigrated?.invoke(migratedId)
                    Log.i(TAG, "Group upgraded to supergroup; retrying sendMessage with $migratedId.")
                    continue
                }
                return parsed.map { it.messageId }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (attempt < 2) {
                    kotlinx.coroutines.delay(450L * (attempt + 1))
                }
            }
        }
        return Result.failure(
            IllegalStateException(
                TelegramConfig.redactSensitive(lastError?.localizedMessage)
                    .ifBlank { "Network error during $operation." }
            )
        )
    }

    private fun <T> extractRetryAfterSeconds(response: Response<TelegramResponse<T>>): Int? {
        val fromBody = response.body()?.parameters?.retryAfter
        if (fromBody != null && fromBody > 0) return fromBody
        return try {
            val source = response.errorBody()?.source() ?: return null
            source.request(8192L)
            val raw = source.peek().readUtf8()
            if (raw.isBlank()) null
            else errorResponseAdapter.fromJson(raw)?.parameters?.retryAfter?.takeIf { it > 0 }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun publishMcqPoll(
        targetChatId: String,
        mcq: McqItem,
        onChatMigrated: ((String) -> Unit)? = null
    ): Result<PublishedPollResult> = withContext(Dispatchers.IO) {
        val tokenError = TelegramConfig.botTokenValidationError()
        if (tokenError != null) {
            return@withContext Result.failure(IllegalStateException(tokenError))
        }
        var activeChatId = TelegramConfig.normalizeAndValidateChatId(targetChatId).getOrElse {
            return@withContext Result.failure(it)
        }

        // Automatically sanitize and clamp to Telegram Poll limits (<=300q, 2..10 distinct <=100 opts, <=200 exp)
        val sanitized = McqJsonParser.sanitizeForTelegramPoll(mcq)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Quiz question must be non-empty with at least 2 distinct options.")
            )
        val cleanQuestion = sanitized.question
        val cleanOptions = sanitized.options
        val cleanExplanation = sanitized.explanation.trim().takeIf { it.isNotEmpty() }
        val sendPollUrl = endpoint("sendPoll")

        var didMigrate = false
        var lastException: Throwable? = null
        for (attempt in 0..2) {
            try {
                val response = api.sendPoll(
                    url = sendPollUrl,
                    request = SendQuizPollRequest(
                        chatId = activeChatId,
                        question = cleanQuestion,
                        options = cleanOptions.map { InputPollOption(text = it) },
                        type = "quiz",
                        correctOptionId = sanitized.correctOptionIndex,
                        explanation = cleanExplanation,
                        isAnonymous = false
                    )
                )
                if (response.code() == 429 && attempt < 2) {
                    val waitSec = extractRetryAfterSeconds(response)?.coerceIn(1, 15) ?: (2 * (attempt + 1))
                    Log.w(TAG, "Telegram HTTP 429 on sendPoll; waiting ${waitSec}s before retry.")
                    kotlinx.coroutines.delay(waitSec * 1000L)
                    continue
                }
                val parsed = parseTelegramResponse(
                    response = response,
                    operation = "Quiz poll publish",
                    resolveBotUsernameOnAccessError = true
                )
                if (parsed.isSuccess) {
                    val result = parsed.getOrThrow()
                    val pollId = result.poll?.id.orEmpty().ifBlank { "msg_${result.messageId}" }
                    Log.i(TAG, "MCQ poll published permanently to Telegram (is_anonymous=false, HTTP ${response.code()}).")
                    return@withContext Result.success(
                        PublishedPollResult(
                            messageId = result.messageId,
                            pollId = pollId
                        )
                    )
                }
                val apiEx = parsed.exceptionOrNull() as? TelegramApiException
                val migratedId = apiEx?.migrateToChatId?.toString()
                if (!didMigrate && !migratedId.isNullOrBlank() && migratedId != activeChatId) {
                    didMigrate = true
                    activeChatId = migratedId
                    onChatMigrated?.invoke(migratedId)
                    Log.i(TAG, "Group upgraded to supergroup; retrying sendPoll with $migratedId.")
                    continue
                }
                return@withContext Result.failure(parsed.exceptionOrNull()!!)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastException = e
                if (attempt < 2) {
                    kotlinx.coroutines.delay(450L * (attempt + 1))
                }
            }
        }
        Log.e(TAG, "Quiz poll publish failed after retries: ${lastException?.javaClass?.simpleName}")
        Result.failure(
            IllegalStateException(
                TelegramConfig.redactSensitive(lastException?.localizedMessage)
                    .ifBlank { "Network error while publishing MCQ poll to Telegram." }
            )
        )
    }

    /**
     * Fetches Telegram poll_answer updates directly via Bot API without Firebase.
     * Uses the tracked offset so student answers are processed incrementally without double-counting.
     * Never sends, edits, or deletes any Telegram messages or polls.
     */
    suspend fun fetchPollAnswers(offset: Long?): Result<PollAnswerBatch> =
        withContext(Dispatchers.IO) {
            val tokenError = TelegramConfig.botTokenValidationError()
            if (tokenError != null) {
                return@withContext Result.failure(IllegalStateException(tokenError))
            }

            try {
                val updatesResp = api.getUpdates(
                    url = endpoint("getUpdates"),
                    request = GetUpdatesRequest(
                        offset = offset,
                        limit = 100,
                        timeout = 0,
                        allowedUpdates = listOf("poll_answer")
                    )
                )
                val updates = parseTelegramResponse(
                    response = updatesResp,
                    operation = "Live poll result sync"
                ).getOrElse {
                    return@withContext Result.failure(it)
                }

                val answers = updates.mapNotNull { it.pollAnswer }
                val nextOffset = if (updates.isNotEmpty()) {
                    updates.maxOf { it.updateId } + 1L
                } else {
                    offset
                }
                Log.i(TAG, "Fetched ${answers.size} poll_answer update(s) from Telegram.")
                Result.success(
                    PollAnswerBatch(
                        answers = answers,
                        nextOffset = nextOffset,
                        rawUpdateCount = updates.size
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Poll answer sync failed: ${e.javaClass.simpleName}")
                Result.failure(
                    IllegalStateException(
                        TelegramConfig.redactSensitive(e.localizedMessage)
                            .ifBlank { "Network error while syncing poll answers from Telegram." }
                    )
                )
            }
        }

    private suspend fun fetchBotUsernameQuietly(): String? {
        getCachedBotUsername()?.let { return it }
        return try {
            val resp = api.getMe(endpoint("getMe"))
            if (resp.isSuccessful && resp.body()?.ok == true) {
                resp.body()?.result?.username?.takeIf { it.isNotBlank() }?.also { cacheBotUsername(it) }
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun <T> parseTelegramResponse(
        response: Response<TelegramResponse<T>>,
        operation: String,
        botUsernameHint: String? = null,
        resolveBotUsernameOnAccessError: Boolean = false
    ): Result<T> {
        val httpCode = response.code()
        if (response.isSuccessful) {
            val body = response.body()
            if (body != null && body.ok && body.result != null) {
                return Result.success(body.result)
            }
            val desc = body?.description.orEmpty()
            val resolvedBot = botUsernameHint ?: getCachedBotUsername() ?: if (resolveBotUsernameOnAccessError && isAccessOrChatError(httpCode, desc)) {
                fetchBotUsernameQuietly()
            } else {
                null
            }
            val message = formatTelegramError(
                operation = operation,
                httpStatus = httpCode,
                telegramErrorCode = body?.errorCode,
                rawDescription = desc,
                migrateToChatId = body?.parameters?.migrateToChatId,
                retryAfterSeconds = body?.parameters?.retryAfter,
                botUsername = resolvedBot
            )
            return Result.failure(
                TelegramApiException(
                    message = message,
                    httpStatus = httpCode,
                    telegramErrorCode = body?.errorCode,
                    rawDescription = desc,
                    migrateToChatId = body?.parameters?.migrateToChatId,
                    retryAfterSeconds = body?.parameters?.retryAfter,
                    isFatalChatOrAuthError = isFatalChatOrAuthFailure(httpCode, desc),
                    isEntityParseError = isEntityParseFailureMessage(desc)
                )
            )
        }

        val errBody = try {
            response.errorBody()?.string()
        } catch (_: Exception) {
            null
        }
        val parsedError = if (!errBody.isNullOrBlank()) {
            try {
                errorResponseAdapter.fromJson(errBody)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        val desc = parsedError?.description.orEmpty()
        val resolvedBot = botUsernameHint ?: getCachedBotUsername() ?: if (resolveBotUsernameOnAccessError && isAccessOrChatError(httpCode, desc)) {
            fetchBotUsernameQuietly()
        } else {
            null
        }
        val message = formatTelegramError(
            operation = operation,
            httpStatus = httpCode,
            telegramErrorCode = parsedError?.errorCode,
            rawDescription = desc,
            migrateToChatId = parsedError?.parameters?.migrateToChatId,
            retryAfterSeconds = parsedError?.parameters?.retryAfter,
            botUsername = resolvedBot
        )
        return Result.failure(
            TelegramApiException(
                message = message,
                httpStatus = httpCode,
                telegramErrorCode = parsedError?.errorCode,
                rawDescription = desc,
                migrateToChatId = parsedError?.parameters?.migrateToChatId,
                retryAfterSeconds = parsedError?.parameters?.retryAfter,
                isFatalChatOrAuthError = isFatalChatOrAuthFailure(httpCode, desc),
                isEntityParseError = isEntityParseFailureMessage(desc)
            )
        )
    }

    companion object {
        private val GROUP_CHAT_TYPES = setOf("group", "supergroup", "channel")
        private val ACTIVE_MEMBER_STATUSES = setOf("creator", "administrator", "member", "restricted")

        internal fun isEntityParseFailureMessage(description: String): Boolean {
            val lower = description.lowercase()
            return "parse entities" in lower ||
                "can't find end" in lower ||
                "unsupported start tag" in lower ||
                "unsupported end tag" in lower ||
                "tg-spoiler" in lower ||
                ("html" in lower && "tag" in lower)
        }

        internal fun isFatalChatOrAuthFailure(httpStatus: Int, description: String): Boolean {
            if (httpStatus == 401 || httpStatus == 403) return true
            val lower = description.lowercase()
            return "chat not found" in lower ||
                "not a member" in lower ||
                "not enough rights" in lower ||
                "have no rights" in lower ||
                "chat_write_forbidden" in lower ||
                "kicked" in lower ||
                "bot was blocked" in lower ||
                "user is deactivated" in lower
        }

        private fun isAccessOrChatError(httpStatus: Int, description: String): Boolean {
            if (httpStatus == 403) return true
            val lower = description.lowercase()
            return "chat not found" in lower ||
                "not a member" in lower ||
                "not enough rights" in lower ||
                "have no rights" in lower ||
                "kicked" in lower ||
                "polls" in lower
        }

        fun formatMembershipStatus(rawStatus: String): String = when (rawStatus.lowercase()) {
            "creator" -> "Owner / Creator"
            "administrator" -> "Administrator"
            "member" -> "Member"
            "restricted" -> "Restricted Member"
            "left" -> "Left"
            "kicked" -> "Removed"
            else -> rawStatus.replaceFirstChar { it.uppercase() }.ifBlank { "Member" }
        }

        fun formatTelegramError(
            operation: String,
            httpStatus: Int,
            telegramErrorCode: Int? = null,
            rawDescription: String? = null,
            migrateToChatId: Long? = null,
            retryAfterSeconds: Int? = null,
            botUsername: String? = null
        ): String {
            val safeDesc = TelegramConfig.redactSensitive(rawDescription).trim()
            val statusLabel = if (telegramErrorCode != null && telegramErrorCode != httpStatus) {
                "HTTP $httpStatus / Telegram $telegramErrorCode"
            } else {
                "HTTP $httpStatus"
            }
            val base = if (safeDesc.isNotBlank()) {
                "$operation failed ($statusLabel): $safeDesc"
            } else {
                "$operation failed ($statusLabel)."
            }
            val botHandle = botUsername?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }?.let { "@$it" }
            val hints = mutableListOf<String>()
            if (migrateToChatId != null) {
                hints.add("Use supergroup Chat ID $migrateToChatId.")
            }
            if (retryAfterSeconds != null && retryAfterSeconds > 0) {
                hints.add("Rate limited — wait ${retryAfterSeconds}s before retrying.")
            }
            if (safeDesc.contains("chat not found", ignoreCase = true) && migrateToChatId == null) {
                if (botHandle != null) {
                    hints.add(
                        "Your token belongs to $botHandle. Add $botHandle as an Admin in the target group/channel, send one message there, then tap Discover Groups to pick the exact Chat ID."
                    )
                } else {
                    hints.add(
                        "Make sure this exact bot is added as an Admin in the group/channel, send one message there, then tap Discover Groups to pick the exact Chat ID."
                    )
                }
            } else if ("poll" in safeDesc.lowercase() && ("right" in safeDesc.lowercase() || "can't send" in safeDesc.lowercase() || "restricted" in safeDesc.lowercase())) {
                hints.add("Enable 'Send Polls' permission for the bot in group settings, or switch Telegram Upload Format to 'Formatted Text'.")
            } else if (isAccessOrChatError(httpStatus, safeDesc) && botHandle != null) {
                hints.add("Ensure $botHandle is an Admin with permission to post messages and polls in that group/channel.")
            }
            return if (hints.isEmpty()) base else "$base ${hints.joinToString(" ")}"
        }
    }
}
