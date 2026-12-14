package com.example.data

import android.util.Log
import com.example.model.McqItem
import com.example.model.NoticeDraft
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

private const val TAG = "TelegramRepo"
private const val TELEGRAM_BASE_URL = "https://api.telegram.org/"

data class TelegramChannelStatus(
    val botUsername: String?,
    val chatTitle: String?,
    val chatType: String?
)

class TelegramRepository {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    /**
     * Explicitly configured with NO disk cache and NO HTTP body/URL logger
     * so bot tokens and educational message/quiz bodies are never cached or logged.
     */
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(null)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val api: TelegramApiService = Retrofit.Builder()
        .baseUrl(TELEGRAM_BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(TelegramApiService::class.java)

    suspend fun verifyChannel(targetChatId: String): Result<TelegramChannelStatus> =
        withContext(Dispatchers.IO) {
            val token = TelegramConfig.botToken()
            if (!TelegramConfig.isBotTokenConfigured()) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "TELEGRAM_BOT_TOKEN is not configured in AI Studio Secrets."
                    )
                )
            }
            val cleanChatId = targetChatId.trim()
            if (cleanChatId.isBlank() || cleanChatId == "YOUR_TELEGRAM_CHAT_ID") {
                return@withContext Result.failure(
                    IllegalStateException(
                        "Target Telegram Chat ID is missing. Configure TELEGRAM_CHAT_ID in Secrets or enter a group ID."
                    )
                )
            }

            try {
                val meResp = api.getMe(token)
                val botUser = parseTelegramResponse(meResp, "Bot verification").getOrElse {
                    return@withContext Result.failure(it)
                }

                val chatResp = api.getChat(token, mapOf("chat_id" to cleanChatId))
                val chatInfo = parseTelegramResponse(chatResp, "Group verification").getOrElse {
                    return@withContext Result.failure(it)
                }

                Log.i(TAG, "Telegram bot and target chat verified.")
                Result.success(
                    TelegramChannelStatus(
                        botUsername = botUser.username,
                        chatTitle = chatInfo.title,
                        chatType = chatInfo.type
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Telegram verification failed: ${e.javaClass.simpleName}")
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
        val token = TelegramConfig.botToken()
        if (!TelegramConfig.isBotTokenConfigured()) {
            return@withContext Result.failure(
                IllegalStateException(
                    "TELEGRAM_BOT_TOKEN is missing. Add it in the AI Studio Secrets panel and rebuild."
                )
            )
        }
        val cleanChatId = targetChatId.trim()
        if (cleanChatId.isBlank() || cleanChatId == "YOUR_TELEGRAM_CHAT_ID") {
            return@withContext Result.failure(
                IllegalStateException(
                    "Target Telegram Chat ID is required before publishing."
                )
            )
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
                token = token,
                request = SendMessageRequest(
                    chatId = cleanChatId,
                    text = text,
                    disableWebPagePreview = true
                )
            )
            val result = parseTelegramResponse(response, "Notice publish").getOrElse {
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

    suspend fun publishMcqPoll(
        targetChatId: String,
        mcq: McqItem
    ): Result<Long> = withContext(Dispatchers.IO) {
        val token = TelegramConfig.botToken()
        if (!TelegramConfig.isBotTokenConfigured()) {
            return@withContext Result.failure(
                IllegalStateException(
                    "TELEGRAM_BOT_TOKEN is missing. Add it in the AI Studio Secrets panel and rebuild."
                )
            )
        }
        val cleanChatId = targetChatId.trim()
        if (cleanChatId.isBlank() || cleanChatId == "YOUR_TELEGRAM_CHAT_ID") {
            return@withContext Result.failure(
                IllegalStateException(
                    "Target Telegram Chat ID is required before publishing."
                )
            )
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
                token = token,
                request = SendQuizPollRequest(
                    chatId = cleanChatId,
                    question = cleanQuestion,
                    options = cleanOptions.map { InputPollOption(text = it) },
                    type = "quiz",
                    correctOptionId = mcq.correctOptionIndex,
                    explanation = cleanExplanation,
                    isAnonymous = true
                )
            )
            val result = parseTelegramResponse(response, "Quiz poll publish").getOrElse {
                return@withContext Result.failure(it)
            }
            Log.i(TAG, "MCQ poll published permanently to Telegram (HTTP ${response.code()}).")
            Result.success(result.messageId)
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

    private fun <T> parseTelegramResponse(
        response: Response<TelegramResponse<T>>,
        operation: String
    ): Result<T> {
        if (response.isSuccessful) {
            val body = response.body()
            if (body != null && body.ok && body.result != null) {
                return Result.success(body.result)
            }
            val desc = TelegramConfig.redactSensitive(body?.description)
                .ifBlank { "Telegram rejected $operation." }
            return Result.failure(IllegalStateException(desc))
        }

        val errBody = try {
            response.errorBody()?.string()
        } catch (_: Exception) {
            null
        }
        val parsedDesc = if (!errBody.isNullOrBlank()) {
            try {
                org.json.JSONObject(errBody).optString("description")
            } catch (_: Exception) {
                ""
            }
        } else {
            ""
        }
        val cleanMsg = TelegramConfig.redactSensitive(parsedDesc)
            .ifBlank { "$operation failed with HTTP ${response.code()}." }
        return Result.failure(IllegalStateException(cleanMsg))
    }
}
