package com.example.model

enum class ContentType(val label: String) {
    NOTICE("Notice"),
    MCQ_QUIZ("MCQ Quiz")
}

enum class NoticeCategory(val label: String) {
    ACADEMIC("Academic"),
    EXAM("Exam"),
    ASSIGNMENT("Assignment"),
    EVENT("Event"),
    URGENT("Urgent")
}

enum class QuizDifficulty(val label: String) {
    FOUNDATIONAL("Foundational"),
    INTERMEDIATE("Intermediate"),
    CHALLENGING("Challenging")
}

data class NoticeDraft(
    val title: String,
    val category: String,
    val audience: String,
    val body: String,
    val actionNote: String
) {
    fun toTelegramMessageText(): String = buildString {
        append("📢 ")
        append(title.trim())
        append("\n")
        append("🏷 ")
        append(category.trim())
        if (audience.isNotBlank()) {
            append(" • 👥 ")
            append(audience.trim())
        }
        append("\n\n")
        append(body.trim())
        if (actionNote.isNotBlank()) {
            append("\n\n📌 ")
            append(actionNote.trim())
        }
    }
}

data class McqItem(
    val question: String,
    val options: List<String>,
    val correctOptionIndex: Int,
    val explanation: String
) {
    val isTelegramValid: Boolean
        get() = question.trim().length in 1..300 &&
            options.size in 2..10 &&
            options.all { it.trim().length in 1..100 } &&
            correctOptionIndex in options.indices &&
            explanation.trim().length <= 200
}

data class QuizDraft(
    val topicTitle: String,
    val items: List<McqItem>
)

sealed interface EphemeralDraft {
    data class Notice(val draft: NoticeDraft) : EphemeralDraft
    data class Quiz(
        val draft: QuizDraft,
        val publishedItemIndices: Set<Int> = emptySet()
    ) : EphemeralDraft
}

data class PublishReceipt(
    val contentType: ContentType,
    val postedCount: Int,
    val firstMessageId: Long
)

sealed interface WorkflowStage {
    data object Compose : WorkflowStage
    data class Generating(val contentType: ContentType) : WorkflowStage
    data class TemporaryPreview(val draft: EphemeralDraft) : WorkflowStage
    data class AdminApproval(
        val draft: EphemeralDraft,
        val adminConfirmed: Boolean = false
    ) : WorkflowStage
    data class Publishing(
        val draft: EphemeralDraft,
        val currentStepIndex: Int,
        val totalSteps: Int
    ) : WorkflowStage
    data class PublishFailed(
        val draft: EphemeralDraft,
        val errorMessage: String
    ) : WorkflowStage
    data class PublishedAndCleared(val receipt: PublishReceipt) : WorkflowStage
}
