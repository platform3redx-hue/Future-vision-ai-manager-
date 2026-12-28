package com.example.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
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
data class TelegramPollUser(
    @Json(name = "id") val id: Long,
    @Json(name = "first_name") val firstName: String? = null,
    @Json(name = "last_name") val lastName: String? = null,
    @Json(name = "username") val username: String? = null
)

@JsonClass(generateAdapter = true)
data class TelegramPollAnswer(
    @Json(name = "poll_id") val pollId: String,
    @Json(name = "user") val user: TelegramPollUser? = null,
    @Json(name = "option_ids") val optionIds: List<Int> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TelegramPollInfo(
    @Json(name = "id") val id: String
)

@JsonClass(generateAdapter = true)
data class TelegramUpdate(
    @Json(name = "update_id") val updateId: Long,
    @Json(name = "message") val message: TelegramMinimalMessage? = null,
    @Json(name = "edited_message") val editedMessage: TelegramMinimalMessage? = null,
    @Json(name = "channel_post") val channelPost: TelegramMinimalMessage? = null,
    @Json(name = "my_chat_member") val myChatMember: TelegramChatMemberUpdated? = null,
    @Json(name = "chat_member") val chatMember: TelegramChatMemberUpdated? = null,
    @Json(name = "poll_answer") val pollAnswer: TelegramPollAnswer? = null
)

@JsonClass(generateAdapter = true)
data class GetUpdatesRequest(
    @Json(name = "offset") val offset: Long? = null,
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
    @Json(name = "message_id") val messageId: Long,
    @Json(name = "poll") val poll: TelegramPollInfo? = null
)

@JsonClass(generateAdapter = true)
data class SendMessageRequest(
    @Json(name = "chat_id") val chatId: String,
    @Json(name = "text") val text: String,
    @Json(name = "parse_mode") val parseMode: String? = null,
    @Json(name = "disable_web_page_preview") val disableWebPagePreview: Boolean = true
)

/**
 * Permanent Telegram Quiz Poll payload.
 * Intentionally omits open_period and close_date so published polls never auto-expire or self-delete.
 * Defaults is_anonymous to false so Telegram delivers poll_answer updates with student identity for Check Details.
 */
@JsonClass(generateAdapter = true)
data class SendQuizPollRequest(
    @Json(name = "chat_id") val chatId: String,
    @Json(name = "question") val question: String,
    @Json(name = "options") val options: List<InputPollOption>,
    @Json(name = "type") val type: String = "quiz",
    @Json(name = "correct_option_id") val correctOptionId: Int,
    @Json(name = "explanation") val explanation: String? = null,
    @Json(name = "is_anonymous") val isAnonymous: Boolean = false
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

    @Multipart
    @POST
    suspend fun sendPhoto(
        @Url url: String,
        @Part("chat_id") chatId: RequestBody,
        @Part photo: MultipartBody.Part,
        @Part("caption") caption: RequestBody? = null
    ): Response<TelegramResponse<TelegramMessageResult>>

    @Multipart
    @POST
    suspend fun sendVideo(
        @Url url: String,
        @Part("chat_id") chatId: RequestBody,
        @Part video: MultipartBody.Part,
        @Part("caption") caption: RequestBody? = null,
        @Part("supports_streaming") supportsStreaming: RequestBody? = null
    ): Response<TelegramResponse<TelegramMessageResult>>

    @Multipart
    @POST
    suspend fun sendDocument(
        @Url url: String,
        @Part("chat_id") chatId: RequestBody,
        @Part document: MultipartBody.Part,
        @Part("caption") caption: RequestBody? = null
    ): Response<TelegramResponse<TelegramMessageResult>>
}
