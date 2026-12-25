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

    /**
     * Explicitly configured with NO disk cache and NO HTTP body/URL logger
     * so bot tokens and educational message/quiz bodies are never cached or logged.
     * Extended writeTimeout supports up to 300 MB videos on Local Bot API servers.
     */
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(null)
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(600, TimeUnit.SECONDS)
        .build()

    private val api: TelegramApiService = Retrofit.Builder()
        .baseUrl(TELEGRAM_BASE_URL)
        .client(okHttpClient)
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
        notice: NoticeDraft
    ): Result<Long> = withContext(Dispatchers.IO) {
        val tokenError = TelegramConfig.botTokenValidationError()
        if (tokenError != null) {
            return@withContext Result.failure(IllegalStateException(tokenError))
        }
        val cleanChatId = TelegramConfig.normalizeAndValidateChatId(targetChatId).getOrElse {
            return@withContext Result.failure(it)
        }

        val text = notice.toTelegramMessageText()
        if (text.length > 4096) {
            return@withContext Result.failure(
                IllegalArgumentException(
                    "Notice exceeds Telegram's 4,096-character message limit (${text.length} chars)."
                )
            )
        }

        try {
            val response = api.sendMessage(
                url = endpoint("sendMessage"),
                request = SendMessageRequest(
                    chatId = cleanChatId,
                    text = text,
                    disableWebPagePreview = true
                )
            )
            val result = parseTelegramResponse(
                response = response,
                operation = "Notice publish",
                resolveBotUsernameOnAccessError = true
            ).getOrElse {
                return@withContext Result.failure(it)
            }
            Log.i(TAG, "Notice published permanently to Telegram (HTTP ${response.code()}).")
            Result.success(result.messageId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Notice publish failed: ${e.javaClass.simpleName}")
            Result.failure(
                IllegalStateException(
                    TelegramConfig.redactSensitive(e.localizedMessage)
                        .ifBlank { "Network error while publishing notice to Telegram." }
                )
            )
        }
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
            val response = api.sendPhoto(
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
                val followUpResp = api.sendMessage(
                    url = endpoint("sendMessage"),
                    request = SendMessageRequest(
                        chatId = cleanChatId,
                        text = fullText,
                        disableWebPagePreview = true
                    )
                )
                parseTelegramResponse(
                    response = followUpResp,
                    operation = "Notice full-text follow-up",
                    resolveBotUsernameOnAccessError = true
                ).getOrElse { err ->
                    return@withContext Result.failure(
                        IllegalStateException(
                            "Poster sent (Message #${result.messageId}), but full notice follow-up failed: ${err.localizedMessage}"
                        )
                    )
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
                    api.sendVideo(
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
                    api.sendDocument(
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
                    api.sendPhoto(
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
                    api.sendPhoto(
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
            okHttpClient.newCall(req).execute().use { resp ->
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

    suspend fun publishMcqPoll(
        targetChatId: String,
        mcq: McqItem
    ): Result<PublishedPollResult> = withContext(Dispatchers.IO) {
        val tokenError = TelegramConfig.botTokenValidationError()
        if (tokenError != null) {
            return@withContext Result.failure(IllegalStateException(tokenError))
        }
        val cleanChatId = TelegramConfig.normalizeAndValidateChatId(targetChatId).getOrElse {
            return@withContext Result.failure(it)
        }

        val cleanQuestion = mcq.question.trim()
        val cleanOptions = mcq.options.map { it.trim() }
        val cleanExplanation = mcq.explanation.trim().takeIf { it.isNotEmpty() }

        if (cleanQuestion.length !in 1..300) {
            return@withContext Result.failure(
                IllegalArgumentException("Quiz question must be between 1 and 300 characters for Telegram Polls.")
            )
        }
        if (cleanOptions.size !in 2..10 || cleanOptions.any { it.length !in 1..100 }) {
            return@withContext Result.failure(
                IllegalArgumentException("Each quiz option must be 1–100 characters (2–10 options).")
            )
        }
        if (mcq.correctOptionIndex !in cleanOptions.indices) {
            return@withContext Result.failure(
                IllegalArgumentException("Select a valid correct answer option before publishing.")
            )
        }
        if ((cleanExplanation?.length ?: 0) > 200) {
            return@withContext Result.failure(
                IllegalArgumentException("Quiz explanation must be 200 characters or fewer for Telegram Polls.")
            )
        }

        try {
            val response = api.sendPoll(
                url = endpoint("sendPoll"),
                request = SendQuizPollRequest(
                    chatId = cleanChatId,
                    question = cleanQuestion,
                    options = cleanOptions.map { InputPollOption(text = it) },
                    type = "quiz",
                    correctOptionId = mcq.correctOptionIndex,
                    explanation = cleanExplanation,
                    isAnonymous = false
                )
            )
            val result = parseTelegramResponse(
                response = response,
                operation = "Quiz poll publish",
                resolveBotUsernameOnAccessError = true
            ).getOrElse {
                return@withContext Result.failure(it)
            }
            val pollId = result.poll?.id.orEmpty().ifBlank { "msg_${result.messageId}" }
            Log.i(TAG, "MCQ poll published permanently to Telegram (HTTP ${response.code()}).")
            Result.success(
                PublishedPollResult(
                    messageId = result.messageId,
                    pollId = pollId
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Quiz poll publish failed: ${e.javaClass.simpleName}")
            Result.failure(
                IllegalStateException(
                    TelegramConfig.redactSensitive(e.localizedMessage)
                        .ifBlank { "Network error while publishing MCQ poll to Telegram." }
                )
            )
        }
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

    private suspend fun fetchBotUsernameQuietly(): String? = try {
        val resp = api.getMe(endpoint("getMe"))
        if (resp.isSuccessful && resp.body()?.ok == true) {
            resp.body()?.result?.username?.takeIf { it.isNotBlank() }
        } else {
            null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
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
            val resolvedBot = botUsernameHint ?: if (resolveBotUsernameOnAccessError && isAccessOrChatError(httpCode, desc)) {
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
            return Result.failure(IllegalStateException(message))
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
        val resolvedBot = botUsernameHint ?: if (resolveBotUsernameOnAccessError && isAccessOrChatError(httpCode, desc)) {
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
        return Result.failure(IllegalStateException(message))
    }

    companion object {
        private val GROUP_CHAT_TYPES = setOf("group", "supergroup", "channel")
        private val ACTIVE_MEMBER_STATUSES = setOf("creator", "administrator", "member", "restricted")

        private fun isAccessOrChatError(httpStatus: Int, description: String): Boolean {
            if (httpStatus == 403) return true
            val lower = description.lowercase()
            return "chat not found" in lower ||
                "not a member" in lower ||
                "not enough rights" in lower ||
                "kicked" in lower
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
            } else if (isAccessOrChatError(httpStatus, safeDesc) && botHandle != null) {
                hints.add("Ensure $botHandle is an Admin with permission to post messages and polls in that group/channel.")
            }
            return if (hints.isEmpty()) base else "$base ${hints.joinToString(" ")}"
        }
    }
}
