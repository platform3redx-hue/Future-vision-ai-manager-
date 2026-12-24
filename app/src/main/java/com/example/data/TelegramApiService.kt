package com.example.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Url

@JsonClass(generateAdapter = true)
data class TelegramResponse<T>(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "result") val result: T? = null,
    @Json(name = "description") val description: String? = null,
    @Json(name = "error_code") val errorCode: Int? = null,
    @Json(name = "parameters") val parameters: TelegramResponseParameters? = null
)

@JsonClass(generateAdapter = true)
data class TelegramResponseParameters(
    @Json(name = "migrate_to_chat_id") val migrateToChatId: Long? = null,
    @Json(name = "retry_after") val retryAfter: Int? = null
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
    @Json(name = "type") val type: String? = null,
    @Json(name = "username") val username: String? = null
)

@JsonClass(generateAdapter = true)
data class TelegramChatMember(
    @Json(name = "status") val status: String? = null
)

@JsonClass(generateAdapter = true)
data class TelegramChatMemberUpdated(
    @Json(name = "chat") val chat: TelegramChatInfo? = null,
    @Json(name = "new_chat_member") val newChatMember: TelegramChatMember? = null
)

/**
 * Minimal update wrapper for group discovery.
 * Intentionally excludes message text, captions, and poll payloads.
 */
@JsonClass(generateAdapter = true)
data class TelegramMinimalMessage(
    @Json(name = "chat") val chat: TelegramChatInfo? = null
)

@JsonClass(generateAdapter = true)
data class TelegramUpdate(
    @Json(name = "update_id") val updateId: Long,
    @Json(name = "message") val message: TelegramMinimalMessage? = null,
    @Json(name = "edited_message") val editedMessage: TelegramMinimalMessage? = null,
    @Json(name = "channel_post") val channelPost: TelegramMinimalMessage? = null,
    @Json(name = "my_chat_member") val myChatMember: TelegramChatMemberUpdated? = null,
    @Json(name = "chat_member") val chatMember: TelegramChatMemberUpdated? = null
)

@JsonClass(generateAdapter = true)
data class GetUpdatesRequest(
    @Json(name = "limit") val limit: Int = 100,
    @Json(name = "timeout") val timeout: Int = 0,
    @Json(name = "allowed_updates") val allowedUpdates: List<String> = listOf(
        "message",
        "edited_message",
        "channel_post",
        "my_chat_member",
        "chat_member"
    )
)

@JsonClass(generateAdapter = true)
data class GetChatRequest(
    @Json(name = "chat_id") val chatId: String
)

@JsonClass(generateAdapter = true)
data class GetChatMemberRequest(
    @Json(name = "chat_id") val chatId: String,
    @Json(name = "user_id") val userId: Long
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
 * Telegram Bot API service strictly restricted to read-only discovery/verification
 * and permanent publishing. Never defines deleteMessage, deleteMessages, editMessageText, or stopPoll.
 * Uses absolute @Url parameters built via TelegramConfig.buildEndpointUrl() so OkHttp/Retrofit
 * never misinterprets `bot<digits>:<token>` as a URI scheme.
 */
interface TelegramApiService {
    @GET
    suspend fun getMe(
        @Url url: String
    ): Response<TelegramResponse<TelegramBotUser>>

    @POST
    suspend fun getUpdates(
        @Url url: String,
        @Body request: GetUpdatesRequest
    ): Response<TelegramResponse<List<TelegramUpdate>>>

    @POST
    suspend fun getChat(
        @Url url: String,
        @Body request: GetChatRequest
    ): Response<TelegramResponse<TelegramChatInfo>>

    @POST
    suspend fun getChatMember(
        @Url url: String,
        @Body request: GetChatMemberRequest
    ): Response<TelegramResponse<TelegramChatMember>>

    @POST
    suspend fun sendMessage(
        @Url url: String,
        @Body request: SendMessageRequest
    ): Response<TelegramResponse<TelegramMessageResult>>

    @POST
    suspend fun sendPoll(
        @Url url: String,
        @Body request: SendQuizPollRequest
    ): Response<TelegramResponse<TelegramMessageResult>>
}
