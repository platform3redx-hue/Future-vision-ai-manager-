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

    @Test
    fun sendQuizPollRequest_defaultsToNonAnonymous() {
        val req = SendQuizPollRequest(
            chatId = "-1003710793935",
            question = "What is the powerhouse of the cell?",
            options = listOf(
                com.example.data.InputPollOption("Nucleus"),
                com.example.data.InputPollOption("Mitochondria")
            ),
            correctOptionId = 1
        )
        assertFalse(req.isAnonymous)
    }

    @Test
    fun telegramModels_parsePollIdAndPollAnswerViaMoshi() {
        val moshi = com.squareup.moshi.Moshi.Builder()
            .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()

        val msgAdapter = moshi.adapter(com.example.data.TelegramMessageResult::class.java)
        val msg = msgAdapter.fromJson("""{"message_id":42,"poll":{"id":"5938471290123"}}""")
        assertEquals(42L, msg?.messageId)
        assertEquals("5938471290123", msg?.poll?.id)

        val updateAdapter = moshi.adapter(com.example.data.TelegramUpdate::class.java)
        val update = updateAdapter.fromJson(
            """{"update_id":101,"poll_answer":{"poll_id":"5938471290123","user":{"id":777,"first_name":"Aarav","last_name":"Sharma","username":"aarav_s"},"option_ids":[1]}}"""
        )
        assertEquals(101L, update?.updateId)
        assertEquals("5938471290123", update?.pollAnswer?.pollId)
        assertEquals(777L, update?.pollAnswer?.user?.id)
        assertEquals("Aarav", update?.pollAnswer?.user?.firstName)
        assertEquals("Sharma", update?.pollAnswer?.user?.lastName)
        assertEquals("aarav_s", update?.pollAnswer?.user?.username)
        assertEquals(listOf(1), update?.pollAnswer?.optionIds)
    }

    @Test
    fun pollLeaderboardCalculator_computesFiltersSortsAndFormats() {
        val polls = listOf(
            com.example.model.PublishedPollRecord(
                pollId = "p1",
                topicName = "Biology Ch 1",
                questionText = "Powerhouse of cell?",
                options = listOf("Ribosome", "Mitochondria"),
                correctOptionId = 1,
                publishedAtEpochMs = 100L
            ),
            com.example.model.PublishedPollRecord(
                pollId = "p2",
                topicName = "Biology Ch 1",
                questionText = "Basic unit of life?",
                options = listOf("Cell", "Atom"),
                correctOptionId = 0,
                publishedAtEpochMs = 200L
            ),
            com.example.model.PublishedPollRecord(
                pollId = "p3",
                topicName = "Physics Ch 1",
                questionText = "SI unit of force?",
                options = listOf("Joule", "Newton"),
                correctOptionId = 1,
                publishedAtEpochMs = 300L
            )
        )
        val answers = listOf(
            com.example.model.StudentAnswerRecord("p1", "Biology Ch 1", 10L, "Riya", "riya_k", listOf(1), true, 1000L),
            com.example.model.StudentAnswerRecord("p2", "Biology Ch 1", 10L, "Riya", "riya_k", listOf(0), true, 1001L),
            com.example.model.StudentAnswerRecord("p1", "Biology Ch 1", 20L, "Aman", "", listOf(0), false, 1002L),
            com.example.model.StudentAnswerRecord("p2", "Biology Ch 1", 20L, "Aman", "", listOf(0), true, 1003L),
            com.example.model.StudentAnswerRecord("p3", "Physics Ch 1", 20L, "Aman", "", listOf(1), true, 1004L)
        )

        val topics = com.example.model.PollLeaderboardCalculator.availableTopics(polls, answers)
        assertEquals(listOf("All Quizzes", "Physics Ch 1", "Biology Ch 1"), topics)

        val (bioSummary, bioRows) = com.example.model.PollLeaderboardCalculator.compute(
            polls, answers, "Biology Ch 1"
        )
        assertEquals(2, bioSummary.totalQuestionsPublished)
        assertEquals(2, bioSummary.totalUniqueStudents)
        assertEquals(2, bioSummary.highestScore)
        assertEquals("Riya", bioRows[0].name)
        assertEquals(1, bioRows[0].rank)
        assertEquals(100, bioRows[0].accuracyPercent)
        assertEquals("Aman", bioRows[1].name)
        assertEquals(2, bioRows[1].rank)
        assertEquals(1, bioRows[1].correctCount)
        assertEquals(1, bioRows[1].wrongCount)
        assertEquals(50, bioRows[1].accuracyPercent)
        assertTrue(bioRows[1].breakdowns[0].selectedOptionText.startsWith("A)"))
        assertTrue(bioRows[1].breakdowns[0].correctOptionText.startsWith("B)"))

        val formatted = com.example.model.PollLeaderboardCalculator.formatLeaderboardForTelegram(
            "Biology Ch 1", bioSummary, bioRows
        )
        assertTrue(formatted.contains("Biology Ch 1"))
        assertTrue(formatted.contains("🥇 Riya (@riya_k) — 2/2 (100%)"))
        assertTrue(formatted.contains("🥈 Aman — 1/2 (50%)"))
    }

    @Test
    fun telegramApiService_exposesSendPhotoAndStillBlocksDelete() {
        val methodNames = TelegramApiService::class.java.declaredMethods.map { it.name.lowercase() }
        assertTrue(methodNames.contains("sendphoto"))
        assertFalse(methodNames.any { "delete" in it || "edit" in it || "stoppoll" in it })
    }

    @Test
    fun noticeDraft_handlesPhotoCaptionLimitAndPosterExtension() {
        val shortNotice = NoticeDraft(
            title = "Holiday Notice",
            category = "Event",
            audience = "All Students",
            body = "College remains closed tomorrow.",
            actionNote = "Classes resume Monday."
        )
        val (shortCaption, shortNeedsFollowUp) = shortNotice.toTelegramPhotoCaption()
        assertFalse(shortNeedsFollowUp)
        assertEquals(shortNotice.toTelegramMessageText(), shortCaption)

        val longNotice = shortNotice.copy(body = "Detail ".repeat(200))
        val (longCaption, longNeedsFollowUp) = longNotice.toTelegramPhotoCaption()
        assertTrue(longNeedsFollowUp)
        assertTrue(longCaption.length <= NoticeDraft.TELEGRAM_PHOTO_CAPTION_LIMIT)
        assertTrue(longCaption.contains("Holiday Notice"))

        val pngPoster = com.example.model.GeneratedPoster(byteArrayOf(1, 2, 3), "image/png", "test")
        val jpgPoster = com.example.model.GeneratedPoster(byteArrayOf(1, 2, 3), "image/jpeg", "test")
        assertEquals("png", pngPoster.fileExtension)
        assertEquals("jpg", jpgPoster.fileExtension)
    }

    @Test
    fun quizSourceImage_andExtractedConcepts_workCorrectly() {
        val imgA = com.example.model.QuizSourceImage(byteArrayOf(10, 20, 30), "image/jpeg", "notes.jpg")
        val imgB = com.example.model.QuizSourceImage(byteArrayOf(10, 20, 30), "image/jpeg", "notes.jpg")
        assertEquals(imgA, imgB)
        assertEquals(imgA.hashCode(), imgB.hashCode())

        val draft = com.example.model.QuizDraft(
            topicTitle = "Cell Biology",
            items = listOf(
                McqItem("Basic unit of life?", listOf("Atom", "Cell", "Tissue", "Organ"), 1, "Cells form tissues.")
            ),
            extractedConcepts = "Cell theory, organelles, and prokaryotic vs eukaryotic structure."
        )
        assertEquals("Cell Biology", draft.topicTitle)
        assertTrue(draft.extractedConcepts.contains("Cell theory"))
    }

    @Test
    fun telegramApiService_exposesSendVideoAndStillBlocksDelete() {
        val methodNames = TelegramApiService::class.java.declaredMethods.map { it.name.lowercase() }
        assertTrue(methodNames.contains("sendvideo"))
        assertTrue(methodNames.contains("sendphoto"))
        assertFalse(methodNames.any { "delete" in it || "edit" in it || "stoppoll" in it })
    }

    @Test
    fun aiContentRepository_parsesQuotaErrorAndRetryDelayWithoutLeakingJson() {
        assertEquals(43, com.example.data.AiContentRepository.parseRetryAfterSeconds("Please retry in 42.5s."))
        assertEquals(75, com.example.data.AiContentRepository.parseRetryAfterSeconds("Please retry in 1m 14.2s."))
        assertNull(com.example.data.AiContentRepository.parseRetryAfterSeconds("No retry hint here"))

        val rawQuotaJson = """
            {
              "error": {
                "code": 429,
                "status": "RESOURCE_EXHAUSTED",
                "message": "You exceeded your current quota, limit: 0 for free_tier_requests. Please retry in 18.4s.",
                "details": [
                  { "retryDelay": "20s" }
                ]
              }
            }
        """.trimIndent()
        val info = com.example.data.AiContentRepository.parsePosterErrorInfo(
            modelId = "gemini-3.1-flash-image",
            httpStatus = 429,
            rawBody = rawQuotaJson,
            suggestedFallback = com.example.model.PosterImageModel.GEMINI_2_5_FLASH_IMAGE,
            nowEpochMs = 1_000L
        )
        assertTrue(info.isQuotaOrRateLimit)
        assertEquals("gemini-3.1-flash-image", info.modelName)
        assertTrue(info.reason.contains("Free Tier image quota exhausted", ignoreCase = true))
        assertFalse(info.reason.contains("{"))
        assertEquals(19, info.retryAfterSeconds)
        assertEquals(20_000L, info.retryUntilEpochMs)
        assertEquals(com.example.model.PosterImageModel.GEMINI_2_5_FLASH_IMAGE, info.suggestedFallbackModel)

        val notFound = com.example.data.AiContentRepository.parsePosterErrorInfo(
            modelId = "gemini-3-pro-image",
            httpStatus = 404,
            rawBody = """{"error":{"code":404,"status":"NOT_FOUND","message":"models/foo not found"}}""",
            suggestedFallback = com.example.model.PosterImageModel.GEMINI_3_1_FLASH_IMAGE
        )
        assertFalse(notFound.isQuotaOrRateLimit)
        assertTrue(notFound.reason.contains("unavailable", ignoreCase = true))
    }

    @Test
    fun galleryMediaLimitsAndFormatting_andPosterFallbacksWork() {
        assertEquals(100L * 1024L * 1024L, com.example.model.GalleryMediaKind.PHOTO.maxBytes)
        assertEquals(300L * 1024L * 1024L, com.example.model.GalleryMediaKind.VIDEO.maxBytes)
        assertEquals(10L * 1024L * 1024L, com.example.model.GalleryMediaKind.STANDARD_PHOTO_LIMIT_BYTES)
        assertEquals(50L * 1024L * 1024L, com.example.model.GalleryMediaKind.STANDARD_CLOUD_BOT_LIMIT_BYTES)
        assertEquals("Unknown size", com.example.model.SelectedGalleryMedia.formatFileSize(0L))
        assertEquals("512 KB", com.example.model.SelectedGalleryMedia.formatFileSize(512L * 1024L))
        assertEquals("2.5 MB", com.example.model.SelectedGalleryMedia.formatFileSize((2.5 * 1024 * 1024).toLong()))

        val fallbacks = com.example.model.PosterImageModel.GEMINI_3_1_FLASH_IMAGE.fallbackCandidates()
        assertFalse(fallbacks.contains(com.example.model.PosterImageModel.GEMINI_3_1_FLASH_IMAGE))
        assertTrue(fallbacks.contains(com.example.model.PosterImageModel.GEMINI_2_5_FLASH_IMAGE))
        assertTrue(fallbacks.contains(com.example.model.PosterImageModel.GEMINI_3_PRO_IMAGE))
    }

    @Test
    fun telegramApiService_exposesSendDocumentAndStillBlocksDelete() {
        val methodNames = TelegramApiService::class.java.declaredMethods.map { it.name.lowercase() }
        assertTrue(methodNames.contains("senddocument"))
        assertTrue(methodNames.contains("sendphoto"))
        assertTrue(methodNames.contains("sendvideo"))
        assertFalse(methodNames.any { "delete" in it || "edit" in it || "stoppoll" in it })
    }

    @Test
    fun telegramConfig_normalizesCustomLocalBotApiBaseUrls() {
        assertEquals(
            TelegramConfig.DEFAULT_API_HOST,
            TelegramConfig.normalizeBaseUrl("").getOrThrow()
        )
        assertEquals(
            "http://192.168.1.10:8081",
            TelegramConfig.normalizeBaseUrl("  http://192.168.1.10:8081/  ").getOrThrow()
        )
        assertTrue(TelegramConfig.normalizeBaseUrl("javascript:alert(1)").isFailure)
        assertTrue(TelegramConfig.normalizeBaseUrl("not-a-url").isFailure)

        assertFalse(TelegramConfig.isCustomLocalBotApi(TelegramConfig.DEFAULT_API_HOST))
        assertTrue(TelegramConfig.isCustomLocalBotApi("http://192.168.1.10:8081"))

        val customUrl = TelegramConfig.buildEndpointUrl(
            method = "sendVideo",
            rawToken = "123456:ABCdef_123-xyz",
            customBaseUrl = "http://192.168.1.10:8081/"
        )
        assertEquals("http://192.168.1.10:8081/bot123456:ABCdef_123-xyz/sendVideo", customUrl)
    }

    @Test
    fun studioSettings_masksKeysAndScheduledJobRoundTripsViaMoshi() {
        assertEquals("", com.example.data.StudioSettingsStore.maskKey("   "))
        assertEquals("••••", com.example.data.StudioSettingsStore.maskKey("123456"))
        assertEquals("••••90ab", com.example.data.StudioSettingsStore.maskKey("AIzaSyTestKey1234567890ab"))

        val moshi = com.squareup.moshi.Moshi.Builder()
            .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
        val adapter = moshi.adapter(com.example.model.ScheduledJobRecord::class.java)
        val original = com.example.model.ScheduledJobRecord(
            id = "job-1",
            type = com.example.model.ScheduledJobType.MCQ_QUIZ,
            title = "Physics Test",
            targetChatId = "-1003710793935",
            scheduledAtEpochMs = 1_700_000_000_000L,
            autoSendSkipApproval = true,
            status = com.example.model.ScheduledJobStatus.SCHEDULED,
            quizTopicTitle = "Optics",
            quizItems = listOf(
                com.example.model.ScheduledMcqItemPayload(
                    question = "Unit of lens power?",
                    options = listOf("Dioptre", "Watt"),
                    correctOptionIndex = 0,
                    explanation = "P = 1/f in meters."
                )
            )
        )
        val decoded = adapter.fromJson(adapter.toJson(original))
        assertEquals(original, decoded)
    }

    @Test
    fun aiContentRepository_supportsUpTo20QuizQuestionsPerBatch() {
        assertEquals(20, com.example.data.AiContentRepository.MAX_QUIZ_QUESTIONS)
        assertEquals(1, com.example.data.AiContentRepository.clampQuizCount(0))
        assertEquals(10, com.example.data.AiContentRepository.clampQuizCount(10))
        assertEquals(20, com.example.data.AiContentRepository.clampQuizCount(20))
        assertEquals(20, com.example.data.AiContentRepository.clampQuizCount(25))
    }

    @Test
    fun voiceAssistant_parsesIstScheduleAndFormatsNumberWiseMcqs() {
        assertEquals(
            "Namaste Piyush sir, boliye abhi kya kar sakti hoon aapke liye?",
            com.example.model.AssistantDefaults.GREETING_HINGLISH
        )
        assertEquals(
            com.example.model.AssistantActionType.GENERATE_MCQ_QUIZ,
            com.example.model.AssistantActionType.fromWire("generate_mcq_quiz")
        )
        assertEquals(
            com.example.model.AssistantActionType.GENERAL_CHAT,
            com.example.model.AssistantActionType.fromWire("unknown_action")
        )

        val numbered = com.example.model.AssistantDefaults.formatMcqItemsNumberWise(
            listOf(
                McqItem("SI unit of force?", listOf("Joule", "Newton"), 1, "Newton"),
                McqItem("2. Powerhouse of cell?", listOf("Mitochondria", "Nucleus"), 0, "ATP"),
                McqItem("3) Chemical symbol of Gold?", listOf("Ag", "Au"), 1, "Aurum")
            )
        )
        assertEquals("1. SI unit of force?", numbered[0].question)
        assertEquals("2. Powerhouse of cell?", numbered[1].question)
        assertEquals("3. Chemical symbol of Gold?", numbered[2].question)

        // Base time: 2026-12-25 10:00 IST (04:30 UTC)
        val calBase = java.util.Calendar.getInstance(com.example.model.AssistantDefaults.IST_TIME_ZONE).apply {
            set(2026, java.util.Calendar.DECEMBER, 25, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val sixPmIntent = com.example.model.AssistantParsedIntent(
            action = com.example.model.AssistantActionType.GENERATE_MCQ_QUIZ,
            shouldSchedule = true,
            scheduledHour24 = 18,
            scheduledMinute = 0,
            dayOffset = 0
        )
        val sixPmEpoch = com.example.model.AssistantDefaults.resolveIstScheduleEpochMs(
            intent = sixPmIntent,
            nowEpochMs = calBase.timeInMillis
        )
        assertEquals("6:00 PM", com.example.model.AssistantDefaults.formatIstShortTime(sixPmEpoch!!))
        assertEquals("6", com.example.model.AssistantDefaults.formatIstSpeechTime(sixPmEpoch))

        // If 9:00 AM is already past (now is 10:00 AM), it should roll to tomorrow 9:00 AM IST
        val pastIntent = com.example.model.AssistantParsedIntent(
            action = com.example.model.AssistantActionType.DRAFT_NOTICE,
            shouldSchedule = true,
            scheduledHour24 = 9,
            scheduledMinute = 30,
            dayOffset = 0
        )
        val rolledEpoch = com.example.model.AssistantDefaults.resolveIstScheduleEpochMs(
            intent = pastIntent,
            nowEpochMs = calBase.timeInMillis
        )!!
        assertTrue(rolledEpoch > calBase.timeInMillis)
        assertEquals("9:30 AM", com.example.model.AssistantDefaults.formatIstShortTime(rolledEpoch))
        assertEquals("9:30", com.example.model.AssistantDefaults.formatIstSpeechTime(rolledEpoch))
    }

    @Test
    fun mcqJsonParser_repairsFencedSmartQuotesTrailingCommasAndDeduplicates() {
        val messy = """
            Here are your MCQs:
            ```json
            {
              "topic": "Mechanics",
              "extractedConcepts": "Newton laws, force, inertia",
              "items": [
                {
                  "question": "1. What is the “SI unit” of force?",
                  "options": ["A) Joule", "B) Newton", "C) Watt", "D) Pascal",],
                  "answer": "B",
                  "explanation": "Force = mass × acceleration.",
                },
                {
                  "question": "Q2. What is the SI unit of force?!",
                  "options": ["Joule", "Newton", "Watt", "Pascal"],
                  "correct_option_index": 1,
                  "reason": "Duplicate question should be removed."
                },
                {
                  "q": "Unit of work?",
                  "choices": ["Joule", "Newton", "Kelvin", "Ampere"],
                  "correctOptionId": 0,
                  "solution": "Work is measured in Joules.",
                },
              ],
            }
            ```
        """.trimIndent()

        val draft = com.example.data.McqJsonParser.parseQuizDraft(messy, "Fallback")
        assertEquals("Mechanics", draft.topicTitle)
        assertEquals(2, draft.items.size)
        assertEquals("Newton", draft.items[0].options[draft.items[0].correctOptionIndex])
        assertEquals("Joule", draft.items[1].options[draft.items[1].correctOptionIndex])
        assertTrue(draft.extractedConcepts.contains("Newton laws"))

        val merged = com.example.data.McqJsonParser.mergeAndDeduplicate(
            drafts = listOf(draft, draft),
            fallbackTitle = "Fallback",
            numberWise = true
        )
        assertEquals(2, merged.items.size)
        assertTrue(merged.items[0].question.startsWith("1. "))
        assertTrue(merged.items[1].question.startsWith("2. "))
    }

    @Test
    fun mcqJsonParser_salvagesTruncatedJsonAndParsesPlainTextFallback() {
        val truncated = """
            {"topicTitle":"Optics","questions":[
              {"question":"Speed of light in vacuum?","options":["3x10^8 m/s","3x10^6 m/s"],"correctOptionIndex":0,"explanation":"Constant c"},
              {"question":"Convex lens converges rays?","options":["True","False"],"correctOptionIndex":0,"explanation":"Converging"},
              {"question":"Cut off mid stre
        """.trimIndent()
        val salvaged = com.example.data.McqJsonParser.parseQuizDraft(truncated, "Optics Fallback")
        assertEquals(2, salvaged.items.size)
        assertEquals("Optics Fallback", salvaged.topicTitle)

        val plainText = """
            1. Chemical symbol of Sodium?
            A) So
            B) Na
            C) Sd
            D) S
            Answer: B
            Explanation: From Latin Natrium.

            Q2. Gas used in photosynthesis?
            (A) Oxygen
            (B) Carbon dioxide
            (C) Nitrogen
            (D) Argon
            Ans: B
        """.trimIndent()
        val fromText = com.example.data.McqJsonParser.parseQuizDraft(plainText, "Chemistry")
        assertEquals(2, fromText.items.size)
        assertEquals("Na", fromText.items[0].options[fromText.items[0].correctOptionIndex])
        assertEquals("Carbon dioxide", fromText.items[1].options[fromText.items[1].correctOptionIndex])
    }

    @Test
    fun mcqJsonParser_sanitizesTelegramPollLimitsAndRemovesDuplicateOptions() {
        val dirty = McqItem(
            question = "Q".repeat(350),
            options = listOf(
                "Alpha",
                "alpha", // duplicate ignoring case
                "   ",   // blank
                "B".repeat(130),
                "C", "D", "E", "F", "G", "H", "I", "J", "K"
            ),
            correctOptionIndex = 3, // points to "BBB..."
            explanation = "E".repeat(260)
        )
        val clean = com.example.data.McqJsonParser.sanitizeForTelegramPoll(dirty)!!
        assertTrue(clean.question.length <= 300)
        assertTrue(clean.options.size in 2..10)
        assertTrue(clean.options.all { it.length in 1..100 })
        assertEquals(clean.options.size, clean.options.map { it.lowercase() }.toSet().size)
        assertTrue(clean.options[clean.correctOptionIndex].startsWith("BBB"))
        assertTrue(clean.explanation.length <= 200)
    }

    @Test
    fun telegramMessageFormatter_escapesHtmlAndChunks20QuestionsUnder4096() {
        assertEquals("&lt;b&gt;a &amp; b&lt;/b&gt;", com.example.data.TelegramMessageFormatter.escapeHtml("<b>a & b</b>"))

        val items = (1..20).map { i ->
            McqItem(
                question = "$i. Compare x < y & evaluate ${"detail ".repeat(35)}",
                options = listOf("x < y", "x > y", "x == y & z", "None"),
                correctOptionIndex = i % 4,
                explanation = "Check inequality < 0 & sign rule."
            )
        }
        val chunks = com.example.data.TelegramMessageFormatter.formatQuizAsMessageChunks("Math <Ch 1> & Algebra", items)
        assertTrue(chunks.size >= 2)
        assertTrue(chunks.all { it.htmlText.length <= com.example.data.TelegramMessageFormatter.TELEGRAM_MESSAGE_LIMIT })
        assertTrue(chunks.all { it.plainText.length <= com.example.data.TelegramMessageFormatter.TELEGRAM_MESSAGE_LIMIT })
        // Every question index 0..19 appears once with no dropped or split items
        assertEquals((0 until 20).toList(), chunks.flatMap { it.itemIndices })
        assertTrue(chunks.first().htmlText.contains("Math &lt;Ch 1&gt; &amp; Algebra"))
        assertTrue(chunks.first().htmlText.contains("x &lt; y"))

        val keyChunks = com.example.data.TelegramMessageFormatter.formatAnswerKeyChunks("Math <Ch 1>", items)
        assertEquals((0 until 20).toList(), keyChunks.flatMap { it.itemIndices })
        assertTrue(keyChunks.all { it.htmlText.length <= com.example.data.TelegramMessageFormatter.TELEGRAM_MESSAGE_LIMIT })
    }

    @Test
    fun scheduledJobRecord_persistsQuizPublishModeAndDefaultsLegacyJson() {
        val moshi = com.squareup.moshi.Moshi.Builder()
            .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
        val adapter = moshi.adapter(com.example.model.ScheduledJobRecord::class.java)
        val formattedJob = com.example.model.ScheduledJobRecord(
            id = "job-fmt",
            type = com.example.model.ScheduledJobType.MCQ_QUIZ,
            title = "Chemistry Quiz",
            targetChatId = "-1003710793935",
            scheduledAtEpochMs = 1_700_000_000_000L,
            autoSendSkipApproval = true,
            status = com.example.model.ScheduledJobStatus.SCHEDULED,
            quizTopicTitle = "Atoms",
            quizPublishMode = com.example.model.QuizPublishMode.FORMATTED_MESSAGES.name
        )
        val roundTripped = adapter.fromJson(adapter.toJson(formattedJob))
        assertEquals(com.example.model.QuizPublishMode.FORMATTED_MESSAGES.name, roundTripped?.quizPublishMode)

        val legacyJson = """
            {
              "id": "job-legacy",
              "type": "MCQ_QUIZ",
              "title": "Legacy Quiz",
              "targetChatId": "-1003710793935",
              "scheduledAtEpochMs": 1700000000000,
              "autoSendSkipApproval": false,
              "status": "SCHEDULED"
            }
        """.trimIndent()
        val legacyDecoded = adapter.fromJson(legacyJson)
        assertEquals(com.example.model.QuizPublishMode.NATIVE_POLLS.name, legacyDecoded?.quizPublishMode)
    }

    @Test
    fun telegramRepository_classifiesFatalErrorsEntityErrorsAndPollPermissionHint() {
        assertTrue(TelegramRepository.isFatalChatOrAuthFailure(401, "Unauthorized"))
        assertTrue(TelegramRepository.isFatalChatOrAuthFailure(403, "Forbidden: bot was kicked"))
        assertTrue(TelegramRepository.isFatalChatOrAuthFailure(400, "Bad Request: chat not found"))
        assertTrue(TelegramRepository.isFatalChatOrAuthFailure(400, "Bad Request: not enough rights to send text messages"))
        assertFalse(TelegramRepository.isFatalChatOrAuthFailure(429, "Too Many Requests: retry after 5"))
        assertFalse(TelegramRepository.isFatalChatOrAuthFailure(500, "Internal Server Error"))

        assertTrue(TelegramRepository.isEntityParseFailureMessage("Bad Request: can't parse entities: Unsupported start tag \"tg-spoiler\""))
        assertTrue(TelegramRepository.isEntityParseFailureMessage("can't find end of the entity"))
        assertFalse(TelegramRepository.isEntityParseFailureMessage("Bad Request: chat not found"))

        val pollRightsHint = TelegramRepository.formatTelegramError(
            operation = "Quiz poll publish",
            httpStatus = 400,
            telegramErrorCode = 400,
            rawDescription = "Bad Request: not enough rights to send polls to the chat"
        )
        assertTrue(pollRightsHint.contains("Send Polls"))
        assertTrue(pollRightsHint.contains("Formatted Text"))

        val longNotice = (1..120).joinToString("\n") { "Paragraph $it: Important announcement for all students with schedule updates." }
        val chunks = com.example.data.TelegramMessageFormatter.splitPlainTextChunks(longNotice)
        assertTrue(chunks.size >= 2)
        assertTrue(chunks.all { it.length <= com.example.data.TelegramMessageFormatter.TELEGRAM_MESSAGE_LIMIT })
        assertTrue(chunks.first().contains("Paragraph 1:"))
        assertTrue(chunks.last().contains("Paragraph 120:"))
    }

    @Test
    fun mcqJsonParser_parsesCompactSchemaAndSalvagesTruncatedCompactItems() {
        val compact = """
            {
              "t": "Thermodynamics",
              "c": "First law, enthalpy, entropy",
              "items": [
                {
                  "q": "SI unit of entropy?",
                  "o": ["J/K", "J/kg", "N/m", "W/K"],
                  "a": 0,
                  "e": "Entropy = Q/T."
                },
                {
                  "q": "Isothermal process keeps what constant?",
                  "o": ["Pressure", "Temperature", "Volume", "Heat"],
                  "a": 1,
                  "e": "Iso = same, thermal = temperature."
                }
              ]
            }
        """.trimIndent()
        val parsed = com.example.data.McqJsonParser.parseQuizDraft(compact, "Fallback")
        assertEquals("Thermodynamics", parsed.topicTitle)
        assertEquals("First law, enthalpy, entropy", parsed.extractedConcepts)
        assertEquals(2, parsed.items.size)
        assertEquals("J/K", parsed.items[0].options[parsed.items[0].correctOptionIndex])
        assertEquals("Temperature", parsed.items[1].options[parsed.items[1].correctOptionIndex])

        val truncatedCompact = """
            {"t":"Electrostatics","c":"Coulomb law","items":[
              {"q":"SI unit of charge?","o":["Coulomb","Volt","Ohm","Ampere"],"a":0,"e":"Charge in C."},
              {"q":"Cut off item","o":["A","B
        """.trimIndent()
        val salvaged = com.example.data.McqJsonParser.parseQuizDraft(truncatedCompact, "Fallback")
        assertEquals(1, salvaged.items.size)
        assertEquals("Coulomb law", salvaged.extractedConcepts)
        assertEquals("Coulomb", salvaged.items[0].options[salvaged.items[0].correctOptionIndex])
    }

    @Test
    fun fastPerformanceConstantsAndCompressionBadge_matchLowLatencyTargets() {
        assertEquals(1100, com.example.data.ImageCompressionHelper.MAX_EDGE_PX)
        assertEquals(72, com.example.data.ImageCompressionHelper.JPEG_QUALITY)
        assertEquals(3, com.example.data.AiContentRepository.NOTES_BATCH_SIZE)
        assertEquals(3, com.example.data.AiContentRepository.NOTES_MAX_CONCURRENCY)

        val badge = com.example.data.ImageCompressionHelper.formatCompressionBadge(
            count = 6,
            originalBytes = 24L * 1024L * 1024L,
            compressedBytes = 720L * 1024L,
            elapsedMs = 200L
        )
        assertEquals("Compressed 6 photos (24.0 MB → 720 KB) in 0.2s", badge)

        val singleBadge = com.example.data.ImageCompressionHelper.formatCompressionBadge(
            count = 1,
            originalBytes = 5L * 1024L * 1024L,
            compressedBytes = 120L * 1024L,
            elapsedMs = 5L
        )
        assertTrue(singleBadge.startsWith("Compressed 1 photo (5.0 MB → 120 KB) in "))
    }

    @Test
    fun geminiKeyPool_prioritizesPrimaryKeyAndSkipsCooledDownSlots() {
        val pool = com.example.data.AiContentRepository.mergeUniqueKeyPool(
            primaryKey = "AIzaPrimaryFreshUpdatedKey_001",
            extraKeys = listOf(
                "AIzaBackupKeySecond_000000002",
                "AIzaPrimaryFreshUpdatedKey_001", // duplicate should not repeat
                "short", // invalid
                "AIzaBackupKeyThird_0000000003"
            )
        )
        assertEquals(3, pool.size)
        assertEquals("AIzaPrimaryFreshUpdatedKey_001", pool[0])
        assertEquals("AIzaBackupKeySecond_000000002", pool[1])
        assertEquals("AIzaBackupKeyThird_0000000003", pool[2])

        val repoModel = "gemini-2.5-flash"
        val now = 1_700_000_000_000L
        com.example.data.AiContentRepository.slotCooldownUntilMs.clear()
        com.example.data.AiContentRepository.markSlotCooldown(repoModel, pool[0], 60_000L, nowMs = now)
        assertTrue(com.example.data.AiContentRepository.isSlotCoolingDown(repoModel, pool[0], nowMs = now + 1_000L))
        val reordered = com.example.data.AiContentRepository.orderKeysByHealth(repoModel, pool, nowMs = now + 1_000L)
        assertEquals(pool[1], reordered[0])
        assertEquals(pool[2], reordered[1])
        assertEquals(pool[0], reordered[2])

        // After cooldown expires or key is marked healthy, primary returns to front
        com.example.data.AiContentRepository.markSlotHealthy(repoModel, pool[0])
        assertFalse(com.example.data.AiContentRepository.isSlotCoolingDown(repoModel, pool[0], nowMs = now + 1_000L))
        assertEquals(pool[0], com.example.data.AiContentRepository.orderKeysByHealth(repoModel, pool, nowMs = now + 1_000L)[0])
        assertEquals(repoModel, com.example.data.AiContentRepository.preferredFastModel.get())
    }

    @Test
    fun bulkKeyParser_and_retryCooldownParser_handleMultiLineAndHours() {
        val parsed = com.example.data.StudioSettingsStore.parseBulkKeys(
            """
            AIzaKeyOne_0000000000001
            short
            AIzaKeyTwo_0000000000002, AIzaKeyOne_0000000000001
            AIzaKeyThree_00000000003
            """.trimIndent()
        )
        assertEquals(3, parsed.size)
        assertEquals("AIzaKeyOne_0000000000001", parsed[0])
        assertEquals("AIzaKeyTwo_0000000000002", parsed[1])
        assertEquals("AIzaKeyThree_00000000003", parsed[2])

        assertEquals(3730, com.example.data.AiContentRepository.parseRetryAfterSeconds("Please retry in 1h 2m 10s"))
        assertEquals(3_730_000L, com.example.data.AiContentRepository.parseRetryCooldownMs("", "Please retry in 1h 2m 10s"))
        assertEquals(15L * 60_000L, com.example.data.AiContentRepository.parseRetryCooldownMs("", "Quota exceeded limit: 20 per day"))

        val now = 1_000_000L
        val cooling = com.example.data.GeminiKeyStatusInfo(
            state = com.example.data.GeminiKeyState.COOLDOWN,
            cooldownUntilMs = now + (2 * 3600 + 14 * 60) * 1000L
        )
        assertEquals("Cooldown 2h 14m", cooling.formatBadge(now))
        assertEquals("Invalid", com.example.data.GeminiKeyStatusInfo(com.example.data.GeminiKeyState.INVALID).formatBadge(now))
        assertEquals("Active", com.example.data.GeminiKeyStatusInfo(com.example.data.GeminiKeyState.ACTIVE).formatBadge(now))
    }
}
