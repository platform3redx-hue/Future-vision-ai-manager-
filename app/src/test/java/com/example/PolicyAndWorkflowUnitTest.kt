package com.example

import com.example.data.GeminiConfig
import com.example.data.SendQuizPollRequest
import com.example.data.TelegramApiService
import com.example.data.TelegramConfig
import com.example.data.TelegramMinimalMessage
import com.example.data.TelegramRepository
import com.example.model.McqItem
import com.example.model.NoticeDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
