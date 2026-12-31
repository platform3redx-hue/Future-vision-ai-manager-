package com.example

import com.example.data.InputPollOption
import com.example.data.SendQuizPollRequest
import com.example.model.PollLeaderboardCalculator
import com.example.model.PublishedPollRecord
import com.example.model.StudentAnswerRecord
import com.example.model.TOPIC_ALL_QUIZZES
import com.example.model.TOPIC_UNTRACKED_POLL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PollTrackingGradingTest {

    @Test
    fun sendQuizPollAndRecord_enforceNonAnonymousByDefault() {
        val req = SendQuizPollRequest(
            chatId = "-1003710793935",
            question = "1. Powerhouse of cell?",
            options = listOf(InputPollOption("Ribosome"), InputPollOption("Mitochondria")),
            correctOptionId = 1
        )
        assertFalse(req.isAnonymous)

        val record = PublishedPollRecord(
            pollId = "poll_101",
            messageId = 55L,
            topicName = "Biology",
            questionText = "1. Powerhouse of cell?",
            options = listOf("Ribosome", "Mitochondria"),
            correctOptionId = 1,
            targetChatId = "-1003710793935",
            publishedAtEpochMs = 1000L,
            quizBatchId = "batch_1"
        )
        assertFalse(record.isAnonymous)
        assertEquals("batch_1", record.quizBatchId)
    }

    @Test
    fun compute_separatesUnmatchedLegacyPollsAndIgnoresRetractedVotes() {
        val trackedPolls = listOf(
            PublishedPollRecord(
                pollId = "p1",
                topicName = "Biology Ch 1",
                questionText = "1. Cell powerhouse?",
                options = listOf("Ribosome", "Mitochondria"),
                correctOptionId = 1,
                publishedAtEpochMs = 100L
            ),
            PublishedPollRecord(
                pollId = "p2",
                topicName = "Biology Ch 1",
                questionText = "2. Chemical formula of water?",
                options = listOf("CO2", "H2O"),
                correctOptionId = 1,
                publishedAtEpochMs = 200L
            )
        )

        val answers = listOf(
            // Even if stale isCorrect was false, strict re-grading against trackedPolls marks p1 right!
            StudentAnswerRecord("p1", "Biology Ch 1", 10L, "Riya", "riya", listOf(1), isCorrect = false, answeredAtEpochMs = 1000L),
            // Empty option_ids = unvoted / retracted -> safely ignored
            StudentAnswerRecord("p2", "Biology Ch 1", 10L, "Riya", "riya", emptyList(), isCorrect = false, answeredAtEpochMs = 1001L),
            // Student Aman gets 1 wrong on tracked poll p1
            StudentAnswerRecord("p1", "Biology Ch 1", 20L, "Aman", "", listOf(0), isCorrect = true, answeredAtEpochMs = 1002L),
            // Unmatched / legacy poll vote -> MUST NOT count as Wrong (0%) in leaderboard
            StudentAnswerRecord("legacy_99", TOPIC_UNTRACKED_POLL, 30L, "Kabir", "kabir", listOf(0), isCorrect = false, answeredAtEpochMs = 1003L),
            StudentAnswerRecord("legacy_99", TOPIC_UNTRACKED_POLL, 10L, "Riya", "riya", listOf(2), isCorrect = false, answeredAtEpochMs = 1004L)
        )

        val topics = PollLeaderboardCalculator.availableTopics(trackedPolls, answers)
        assertFalse(topics.contains(TOPIC_UNTRACKED_POLL))
        assertEquals(listOf(TOPIC_ALL_QUIZZES, "Biology Ch 1"), topics)

        val (summary, rows) = PollLeaderboardCalculator.compute(trackedPolls, answers, TOPIC_ALL_QUIZZES)

        // Debug & unmatched counts
        assertEquals(2, summary.trackedPollCount)
        assertEquals(2, summary.totalQuestionsPublished)
        assertEquals(2, summary.matchedResponseCount)
        assertEquals(1, summary.unmatchedPollCount)
        assertEquals(2, summary.unmatchedResponseCount)

        // Leaderboard strictly contains ONLY matched students (Kabir excluded!)
        assertEquals(2, summary.totalUniqueStudents)
        assertEquals(2, rows.size)
        assertEquals(1, summary.totalCorrect)
        assertEquals(1, summary.totalWrong)
        assertEquals(50, summary.overallAccuracyPercent)
        assertEquals(1, summary.highestScore)
        assertEquals(2, summary.highestScoreOutOf)

        // Riya re-graded to 1/1 (100%), retracted p2 ignored, legacy_99 excluded
        assertEquals("Riya", rows[0].name)
        assertEquals(1, rows[0].totalAttempted)
        assertEquals(1, rows[0].correctCount)
        assertEquals(0, rows[0].wrongCount)
        assertEquals(100, rows[0].accuracyPercent)

        // Aman re-graded to 0/1 (0%) despite stale isCorrect = true
        assertEquals("Aman", rows[1].name)
        assertEquals(1, rows[1].totalAttempted)
        assertEquals(0, rows[1].correctCount)
        assertEquals(1, rows[1].wrongCount)
        assertEquals(0, rows[1].accuracyPercent)
    }

    @Test
    fun formatLeaderboardForTelegram_includesAccuracyAndExcludesUnmatched() {
        val tracked = listOf(
            PublishedPollRecord("p1", topicName = "Physics", questionText = "1. SI unit?", options = listOf("Joule", "Newton"), correctOptionId = 1)
        )
        val answers = listOf(
            StudentAnswerRecord("p1", "Physics", 1L, "Dev", "dev_k", listOf(1), true, 100L),
            StudentAnswerRecord("legacy_1", TOPIC_UNTRACKED_POLL, 2L, "Ghost", "", listOf(0), false, 101L)
        )
        val (summary, rows) = PollLeaderboardCalculator.compute(tracked, answers, "Physics")
        val text = PollLeaderboardCalculator.formatLeaderboardForTelegram("Physics", summary, rows)
        assertTrue(text.contains("Accuracy: 100%"))
        assertTrue(text.contains("Dev (@dev_k)"))
        assertFalse(text.contains("Ghost"))
    }
}
