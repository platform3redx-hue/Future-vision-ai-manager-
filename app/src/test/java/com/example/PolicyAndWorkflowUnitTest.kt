package com.example

import com.example.data.GeminiConfig
import com.example.data.SendQuizPollRequest
import com.example.data.TelegramApiService
import com.example.data.TelegramConfig
import com.example.data.TelegramMinimalMessage
import com.example.data.TelegramRepository
import com.example.model.McqItem
import com.example.model.NoticeDraft
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PolicyAndWorkflowUnitTest {

    @Test
    fun telegramApiService_neverExposesDeleteOrEditEndpoints() {
        val methodNames = TelegramApiService::class.java.declaredMethods.map { it.name.lowercase() }
        assertFalse(methodNames.any { "delete" in it })
        assertFalse(methodNames.any { "edit" in it })
        assertFalse(methodNames.any { "stoppoll" in it })
        assertTrue(methodNames.contains("getupdates"))
        assertTrue(methodNames.contains("getchat"))
        assertTrue(methodNames.contains("getchatmember"))
        assertTrue(methodNames.contains("sendmessage"))
        assertTrue(methodNames.contains("sendpoll"))
    }

    @Test
    fun telegramMinimalMessage_doesNotCaptureMessageTextOrPolls() {
        val fieldNames = TelegramMinimalMessage::class.java.declaredFields.map { it.name.lowercase() }
        assertFalse(fieldNames.any { "text" in it || "poll" in it || "caption" in it })
        assertTrue(fieldNames.contains("chat"))
    }

    @Test
    fun telegramRepository_formatsBotMembershipStatuses() {
        assertEquals("Administrator", TelegramRepository.formatMembershipStatus("administrator"))
        assertEquals("Member", TelegramRepository.formatMembershipStatus("member"))
        assertEquals("Owner / Creator", TelegramRepository.formatMembershipStatus("creator"))
    }

    @Test
    fun telegramConfig_normalizesTokenAndBuildsValidAbsoluteUrls() {
        val rawWithBotPrefixAndQuotes = "  \"bot123456789:AAH_testToken-1234567890\"  "
        val normalized = TelegramConfig.normalizeBotToken(rawWithBotPrefixAndQuotes)
        assertEquals("123456789:AAH_testToken-1234567890", normalized)
        assertNull(TelegramConfig.botTokenValidationError(rawWithBotPrefixAndQuotes))

        val getMeUrl = TelegramConfig.buildEndpointUrl("getMe", rawWithBotPrefixAndQuotes)
        assertEquals("https://api.telegram.org/bot123456789:AAH_testToken-1234567890/getMe", getMeUrl)
        assertFalse(getMeUrl.contains("botbot"))
        assertFalse(getMeUrl.contains("REDACTED"))
        // Verify OkHttp parses the absolute URL cleanly without RFC 3986 relative-scheme error
        assertEquals("/bot123456789:AAH_testToken-1234567890/getMe", getMeUrl.toHttpUrl().encodedPath)

        val sendMessageUrl = TelegramConfig.buildEndpointUrl("sendMessage", "123456789:AAH_testToken-1234567890")
        assertEquals("https://api.telegram.org/bot123456789:AAH_testToken-1234567890/sendMessage", sendMessageUrl)
    }

    @Test(expected = IllegalStateException::class)
    fun telegramConfig_rejectsRedactedTokenBeforeBuildingUrl() {
        TelegramConfig.buildEndpointUrl("getMe", "[REDACTED_BOT_TOKEN]")
    }

    @Test
    fun telegramConfig_validatesTokenFormatAndRejectsPlaceholders() {
        assertFalse(TelegramConfig.isValidBotToken(""))
        assertFalse(TelegramConfig.isValidBotToken("YOUR_TELEGRAM_BOT_TOKEN"))
        assertFalse(TelegramConfig.isValidBotToken("[REDACTED_BOT_TOKEN]"))
        assertFalse(TelegramConfig.isValidBotToken("bot[REDACTED_BOT_TOKEN]"))
        assertFalse(TelegramConfig.isValidBotToken("not-a-valid-token"))
        assertTrue(TelegramConfig.isValidBotToken("123456:ABCdef_123-xyz"))
    }

    @Test
    fun telegramConfig_normalizesSupergroupChatIds() {
        assertEquals("-1003710793935", TelegramConfig.normalizeAndValidateChatId("1003710793935").getOrThrow())
        assertEquals("-1003710793935", TelegramConfig.normalizeAndValidateChatId("  -1003710793935  ").getOrThrow())
        assertEquals("-123456789", TelegramConfig.normalizeAndValidateChatId("-123456789").getOrThrow())
        assertEquals("@futurevision_11th", TelegramConfig.normalizeAndValidateChatId("@futurevision_11th").getOrThrow())
        assertTrue(TelegramConfig.normalizeAndValidateChatId("").isFailure)
        assertTrue(TelegramConfig.normalizeAndValidateChatId("YOUR_TELEGRAM_CHAT_ID").isFailure)
        assertTrue(TelegramConfig.normalizeAndValidateChatId("3710793935").isFailure)
        assertTrue(TelegramConfig.normalizeAndValidateChatId("bad chat id").isFailure)
    }

    @Test
    fun telegramRepository_formatsHttpStatusAndDescriptionWithHintsAndRedaction() {
        val migrated = TelegramRepository.formatTelegramError(
            operation = "Notice publish",
            httpStatus = 400,
            telegramErrorCode = 400,
            rawDescription = "Bad Request: group chat was upgraded to a supergroup chat",
            migrateToChatId = -1003710793935L
        )
        assertTrue(migrated.contains("HTTP 400"))
        assertTrue(migrated.contains("upgraded to a supergroup"))
        assertTrue(migrated.contains("-1003710793935"))

        val rateLimited = TelegramRepository.formatTelegramError(
            operation = "Quiz poll publish",
            httpStatus = 429,
            telegramErrorCode = 429,
            rawDescription = "Too Many Requests: retry after 12",
            retryAfterSeconds = 12
        )
        assertTrue(rateLimited.contains("HTTP 429"))
        assertTrue(rateLimited.contains("12s"))

        val redacted = TelegramRepository.formatTelegramError(
            operation = "Bot verification",
            httpStatus = 401,
            rawDescription = "Unauthorized calling https://api.telegram.org/bot123456:ABC-DEF_xyz/getMe"
        )
        assertFalse(redacted.contains("123456:ABC-DEF_xyz"))
        assertTrue(redacted.contains("bot[REDACTED]"))

        val chatNotFound = TelegramRepository.formatTelegramError(
            operation = "Group verification",
            httpStatus = 400,
            telegramErrorCode = 400,
            rawDescription = "Bad Request: chat not found",
            botUsername = "future_vision_bot"
        )
        assertTrue(chatNotFound.contains("@future_vision_bot"))
        assertTrue(chatNotFound.contains("Discover Groups"))

        val forbidden = TelegramRepository.formatTelegramError(
            operation = "Quiz poll publish",
            httpStatus = 403,
            telegramErrorCode = 403,
            rawDescription = "Forbidden: bot is not a member of the supergroup chat",
            botUsername = "@future_vision_bot"
        )
        assertTrue(forbidden.contains("@future_vision_bot"))
        assertFalse(forbidden.contains("@@future_vision_bot"))
    }

    @Test
    fun sendQuizPollRequest_neverContainsExpirationFields() {
        val fieldNames = SendQuizPollRequest::class.java.declaredFields.map { it.name.lowercase() }
        assertFalse(fieldNames.any { "open_period" in it || "openperiod" in it })
        assertFalse(fieldNames.any { "close_date" in it || "closedate" in it })
    }

    @Test
    fun telegramConfig_redactsBotTokensInErrorStrings() {
        val sample = "HTTP error calling https://api.telegram.org/bot123456:ABC-DEF_xyz/sendMessage"
        val redacted = TelegramConfig.redactSensitive(sample)
        assertFalse(redacted.contains("123456:ABC-DEF_xyz"))
        assertTrue(redacted.contains("bot[REDACTED]"))
    }

    @Test
    fun geminiConfig_redactsApiKeysInErrorStrings() {
        val sample = "Failed with key AIzaSyDummyKey1234567890AbCdEfGhIj"
        val redacted = GeminiConfig.redactSensitive(sample)
        assertFalse(redacted.contains("AIzaSyDummyKey1234567890AbCdEfGhIj"))
        assertTrue(redacted.contains("[REDACTED_GEMINI_KEY]"))
    }

    @Test
    fun mcqItem_validatesTelegramPollCharacterLimits() {
        val valid = McqItem(
            question = "What is the time complexity of binary search?",
            options = listOf("O(1)", "O(log n)", "O(n)", "O(n log n)"),
            correctOptionIndex = 1,
            explanation = "Each step halves the search interval."
        )
        assertTrue(valid.isTelegramValid)

        val tooLongQuestion = valid.copy(question = "x".repeat(301))
        assertFalse(tooLongQuestion.isTelegramValid)

        val tooLongOption = valid.copy(options = listOf("a".repeat(101), "b", "c", "d"))
        assertFalse(tooLongOption.isTelegramValid)

        val tooLongExplanation = valid.copy(explanation = "e".repeat(201))
        assertFalse(tooLongExplanation.isTelegramValid)
    }

    @Test
    fun noticeDraft_formatsCleanTelegramMessage() {
        val notice = NoticeDraft(
            title = "Lab Rescheduled",
            category = "Academic",
            audience = "CS Sem 4",
            body = "Tomorrow's lab moves to Room 302.",
            actionNote = "Bring laptops by 2 PM."
        )
        val formatted = notice.toTelegramMessageText()
        assertTrue(formatted.contains("Lab Rescheduled"))
        assertTrue(formatted.contains("Academic"))
        assertTrue(formatted.contains("CS Sem 4"))
        assertTrue(formatted.contains("Tomorrow's lab moves to Room 302."))
        assertTrue(formatted.contains("Bring laptops by 2 PM."))
    }
}
