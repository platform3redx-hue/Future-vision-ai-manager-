package com.example.model

import com.squareup.moshi.JsonClass
import kotlin.math.roundToInt

const val TOPIC_ALL_QUIZZES = "All Quizzes"
const val TOPIC_UNTRACKED_POLL = "Untracked Telegram Poll"

@JsonClass(generateAdapter = true)
data class PublishedPollRecord(
    val pollId: String,
    val messageId: Long = 0L,
    val topicName: String,
    val questionText: String,
    val options: List<String>,
    val correctOptionId: Int,
    val targetChatId: String = "",
    val publishedAtEpochMs: Long = 0L,
    val quizBatchId: String = "",
    val isAnonymous: Boolean = false
)

@JsonClass(generateAdapter = true)
data class StudentAnswerRecord(
    val pollId: String,
    val topicName: String,
    val userId: Long,
    val name: String,
    val username: String = "",
    val optionIds: List<Int> = emptyList(),
    val isCorrect: Boolean = false,
    val answeredAtEpochMs: Long = 0L,
    val isMatched: Boolean? = null
) {
    val compositeKey: String
        get() = "${pollId}_${userId}"
}

data class PollAnswerApplySummary(
    val appliedCount: Int = 0,
    val matchedCount: Int = 0,
    val unmatchedCount: Int = 0,
    val retractedCount: Int = 0,
    val trackedCount: Int = 0
)

data class PollRegradeSummary(
    val trackedCount: Int = 0,
    val matchedCount: Int = 0,
    val unmatchedCount: Int = 0,
    val retractedRemovedCount: Int = 0
)

data class StudentQuestionBreakdown(
    val pollId: String,
    val topicName: String,
    val questionText: String,
    val selectedOptionText: String,
    val correctOptionText: String,
    val isCorrect: Boolean,
    val answeredAtEpochMs: Long
)

data class StudentLeaderboardRow(
    val rank: Int,
    val userId: Long,
    val name: String,
    val username: String,
    val totalAttempted: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val accuracyPercent: Int,
    val breakdowns: List<StudentQuestionBreakdown>
)

data class PollResultsSummary(
    val totalQuestionsPublished: Int = 0,
    val totalUniqueStudents: Int = 0,
    val highestScore: Int = 0,
    val highestScoreOutOf: Int = 0,
    val totalCorrect: Int = 0,
    val totalWrong: Int = 0,
    val overallAccuracyPercent: Int = 0,
    val trackedPollCount: Int = 0,
    val matchedResponseCount: Int = 0,
    val unmatchedPollCount: Int = 0,
    val unmatchedResponseCount: Int = 0
)

data class PollTrackingSnapshot(
    val publishedPolls: List<PublishedPollRecord> = emptyList(),
    val studentAnswers: List<StudentAnswerRecord> = emptyList(),
    val lastPollAnswerOffset: Long? = null
)

object PollLeaderboardCalculator {

    fun availableTopics(
        polls: List<PublishedPollRecord>,
        answers: List<StudentAnswerRecord>
    ): List<String> {
        val topics = linkedSetOf<String>()
        polls.sortedByDescending { it.publishedAtEpochMs }
            .map { it.topicName.trim() }
            .filter { it.isNotBlank() && !it.equals(TOPIC_UNTRACKED_POLL, ignoreCase = true) }
            .forEach(topics::add)
        val trackedIds = polls.map { it.pollId }.toSet()
        answers.asSequence()
            .filter { it.pollId in trackedIds }
            .map { it.topicName.trim() }
            .filter { it.isNotBlank() && !it.equals(TOPIC_UNTRACKED_POLL, ignoreCase = true) }
            .forEach(topics::add)
        return listOf(TOPIC_ALL_QUIZZES) + topics.toList()
    }

    fun compute(
        polls: List<PublishedPollRecord>,
        answers: List<StudentAnswerRecord>,
        selectedTopic: String
    ): Pair<PollResultsSummary, List<StudentLeaderboardRow>> {
        val filterAll = selectedTopic.isBlank() || selectedTopic == TOPIC_ALL_QUIZZES
        val pollsById = polls.associateBy { it.pollId }

        val filteredPolls = if (filterAll) {
            polls.distinctBy { it.pollId }
        } else {
            polls.distinctBy { it.pollId }
                .filter { it.topicName.equals(selectedTopic, ignoreCase = true) }
        }
        val filteredPollIds = filteredPolls.map { it.pollId }.toSet()

        // Always ignore empty/retracted votes safely
        val nonEmptyAnswers = answers.filter { it.optionIds.isNotEmpty() }

        // Separate strictly matched answers from unmatched/legacy polls
        val matchedAll = nonEmptyAnswers.filter { it.pollId in pollsById }
        val unmatchedAll = nonEmptyAnswers.filter { it.pollId !in pollsById }
        val unmatchedPollIds = unmatchedAll.map { it.pollId }.toSet()

        val matchedInFilter = if (filterAll) {
            matchedAll
        } else {
            matchedAll.filter { it.pollId in filteredPollIds }
        }

        val groupedByStudent = matchedInFilter.groupBy { it.userId }
        val unsortedRows = groupedByStudent.values.map { studentAnsList ->
            val latest = studentAnsList.maxByOrNull { it.answeredAtEpochMs } ?: studentAnsList.first()
            val breakdowns = studentAnsList
                .distinctBy { it.pollId }
                .sortedBy { it.answeredAtEpochMs }
                .mapNotNull { ans ->
                    val poll = pollsById[ans.pollId] ?: return@mapNotNull null
                    val selectedIdx = ans.optionIds.firstOrNull() ?: return@mapNotNull null
                    val selectedText = if (selectedIdx in poll.options.indices) {
                        "${optionLetter(selectedIdx)}) ${poll.options[selectedIdx]}"
                    } else {
                        "Option ${optionLetter(selectedIdx)}"
                    }
                    val correctText = if (poll.correctOptionId in poll.options.indices) {
                        "${optionLetter(poll.correctOptionId)}) ${poll.options[poll.correctOptionId]}"
                    } else {
                        "Option ${optionLetter(poll.correctOptionId)}"
                    }
                    // Strict grading against trackedPolls answer key
                    val isRight = poll.correctOptionId == selectedIdx
                    StudentQuestionBreakdown(
                        pollId = ans.pollId,
                        topicName = poll.topicName,
                        questionText = poll.questionText,
                        selectedOptionText = selectedText,
                        correctOptionText = correctText,
                        isCorrect = isRight,
                        answeredAtEpochMs = ans.answeredAtEpochMs
                    )
                }

            val totalAttempted = breakdowns.size
            val correctCount = breakdowns.count { it.isCorrect }
            val wrongCount = totalAttempted - correctCount
            val accuracyPercent = if (totalAttempted > 0) {
                ((correctCount.toDouble() / totalAttempted.toDouble()) * 100.0).roundToInt()
            } else {
                0
            }

            StudentLeaderboardRow(
                rank = 0,
                userId = latest.userId,
                name = latest.name.ifBlank { "Student ${latest.userId}" },
                username = latest.username,
                totalAttempted = totalAttempted,
                correctCount = correctCount,
                wrongCount = wrongCount,
                accuracyPercent = accuracyPercent,
                breakdowns = breakdowns
            )
        }.filter { it.totalAttempted > 0 }

        val sortedRows = unsortedRows.sortedWith(
            compareByDescending<StudentLeaderboardRow> { it.correctCount }
                .thenByDescending { it.accuracyPercent }
                .thenBy { it.wrongCount }
                .thenBy { it.name.lowercase() }
        ).mapIndexed { idx, row -> row.copy(rank = idx + 1) }

        val totalCorrect = sortedRows.sumOf { it.correctCount }
        val totalWrong = sortedRows.sumOf { it.wrongCount }
        val totalMatchedVotes = totalCorrect + totalWrong
        val overallAccuracy = if (totalMatchedVotes > 0) {
            ((totalCorrect.toDouble() / totalMatchedVotes.toDouble()) * 100.0).roundToInt()
        } else {
            0
        }

        val highest = sortedRows.maxOfOrNull { it.correctCount } ?: 0
        val outOf = filteredPolls.size

        val summary = PollResultsSummary(
            totalQuestionsPublished = filteredPolls.size,
            totalUniqueStudents = sortedRows.size,
            highestScore = highest,
            highestScoreOutOf = outOf,
            totalCorrect = totalCorrect,
            totalWrong = totalWrong,
            overallAccuracyPercent = overallAccuracy,
            trackedPollCount = polls.distinctBy { it.pollId }.size,
            matchedResponseCount = totalMatchedVotes,
            unmatchedPollCount = unmatchedPollIds.size,
            unmatchedResponseCount = unmatchedAll.size
        )
        return summary to sortedRows
    }

    fun formatLeaderboardForTelegram(
        topicLabel: String,
        summary: PollResultsSummary,
        leaderboard: List<StudentLeaderboardRow>
    ): String = buildString {
        appendLine("🏆 QUIZ LEADERBOARD — ${topicLabel.ifBlank { TOPIC_ALL_QUIZZES }}")
        appendLine("━━━━━━━━━━━━━━━━━━━━")
        appendLine("📝 Questions: ${summary.totalQuestionsPublished}  |  👥 Students: ${summary.totalUniqueStudents}")
        if (summary.highestScoreOutOf > 0) {
            appendLine("⭐ Top Score: ${summary.highestScore}/${summary.highestScoreOutOf}  |  🎯 Accuracy: ${summary.overallAccuracyPercent}%")
        }
        appendLine()
        if (leaderboard.isEmpty()) {
            append("No matched student responses synced yet.")
        } else {
            leaderboard.forEachIndexed { idx, row ->
                val medal = when (row.rank) {
                    1 -> "🥇"
                    2 -> "🥈"
                    3 -> "🥉"
                    else -> "#${row.rank}"
                }
                val handle = row.username.trim().removePrefix("@")
                    .takeIf { it.isNotBlank() }?.let { " (@$it)" } ?: ""
                append("$medal ${row.name}$handle — ${row.correctCount}/${row.totalAttempted} (${row.accuracyPercent}%)")
                if (idx != leaderboard.lastIndex) {
                    appendLine()
                }
            }
        }
    }

    fun optionLetter(index: Int): String {
        return if (index in 0..25) ('A' + index).toString() else (index + 1).toString()
    }
}
