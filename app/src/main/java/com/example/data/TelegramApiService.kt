package com.example.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

@JsonClass(generateAdapter = true)
data class TelegramResponse<T>(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "result") val result: T? = null,
    @Json(name = "description") val description: String? = null,
    @Json(name = "error_code") val errorCode: Int? = null
)

@JsonClass(generateAdapter = true)
data class TelegramBotUser(
    @Json(name = "id") val id: Long,
    @Json(name = "is_bot") val isBot: Boolean = true,
    @Json(name = "username") val username: String? = null,
    @Json(name = "first_name") val firstName: String? = null
)

@JsonClass(generateAdapter = true)
data class TelegramChatInfo(
    @Json(name = "id") val id: Long,
    @Json(name = "title") val title: String? = null,
    @Json(name = "type") val type: String? = null
)

@JsonClass(generateAdapter = true)
data class TelegramMessageResult(
    @Json(name = "message_id") val messageId: Long
)

@JsonClass(generateAdapter = true)
data class SendMessageRequest(
    @Json(name = "chat_id") val chatId: String,
    @Json(name = "text") val text: String,
    @Json(name = "disable_web_page_preview") val disableWebPagePreview: Boolean = true
)

/**
 * Permanent Telegram Quiz Poll payload.
 * Intentionally omits open_period and close_date so published polls never auto-expire or self-delete.
 */
@JsonClass(generateAdapter = true)
data class SendQuizPollRequest(
    @Json(name = "chat_id") val chatId: String,
    @Json(name = "question") val question: String,
    @Json(name = "options") val options: List<InputPollOption>,
    @Json(name = "type") val type: String = "quiz",
    @Json(name = "correct_option_id") val correctOptionId: Int,
    @Json(name = "explanation") val explanation: String? = null,
    @Json(name = "is_anonymous") val isAnonymous: Boolean = true
)

@JsonClass(generateAdapter = true)
data class InputPollOption(
    @Json(name = "text") val text: String
)

/**
 * Telegram Bot API service strictly restricted to read-only verification and permanent publishing.
 * Never defines deleteMessage, deleteMessages, editMessageText, or stopPoll.
 */
interface TelegramApiService {
    @GET("bot{token}/getMe")
    suspend fun getMe(
        @Path(value = "token", encoded = true) token: String
    ): Response<TelegramResponse<TelegramBotUser>>

    @POST("bot{token}/getChat")
    suspend fun getChat(
        @Path(value = "token", encoded = true) token: String,
        @Body body: Map<String, String>
    ): Response<TelegramResponse<TelegramChatInfo>>

    @POST("bot{token}/sendMessage")
    suspend fun sendMessage(
        @Path(value = "token", encoded = true) token: String,
        @Body request: SendMessageRequest
    ): Response<TelegramResponse<TelegramMessageResult>>

    @POST("bot{token}/sendPoll")
    suspend fun sendPoll(
        @Path(value = "token", encoded = true) token: String,
        @Body request: SendQuizPollRequest
    ): Response<TelegramResponse<TelegramMessageResult>>
}
