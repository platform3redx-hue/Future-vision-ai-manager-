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

/**
 * Ephemeral AI-generated poster held strictly in RAM for Notice broadcasts.
 * Never written to disk, database, or cache.
 */
data class GeneratedPoster(
    val imageBytes: ByteArray,
    val mimeType: String = "image/jpeg",
    val prompt: String = ""
) {
    val fileExtension: String
        get() = when {
            mimeType.contains("png", ignoreCase = true) -> "png"
            mimeType.contains("webp", ignoreCase = true) -> "webp"
            else -> "jpg"
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GeneratedPoster) return false
        return imageBytes.contentEquals(other.imageBytes) &&
            mimeType == other.mimeType &&
            prompt == other.prompt
    }

    override fun hashCode(): Int {
        var result = imageBytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + prompt.hashCode()
        return result
    }
}

/**
 * Ephemeral source photo/screenshot selected via zero-permission Android Photo Picker
 * for the Image-to-MCQ AI Vision pipeline. Held strictly in RAM and never written to disk.
 */
data class QuizSourceImage(
    val imageBytes: ByteArray,
    val mimeType: String = "image/jpeg",
    val displayName: String = "Selected image"
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QuizSourceImage) return false
        return imageBytes.contentEquals(other.imageBytes) &&
            mimeType == other.mimeType &&
            displayName == other.displayName
    }

    override fun hashCode(): Int {
        var result = imageBytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + displayName.hashCode()
        return result
    }
}

data class NoticeDraft(
    val title: String,
    val category: String,
    val audience: String,
    val body: String,
    val actionNote: String,
    val poster: GeneratedPoster? = null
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

    /**
     * Telegram sendPhoto allows up to 1,024 characters in the caption.
     * When the full notice fits, return it verbatim; otherwise return a clean header caption
     * and signal the caller to follow up with the full notice text via sendMessage.
     */
    fun toTelegramPhotoCaption(): Pair<String, Boolean> {
        val full = toTelegramMessageText()
        if (full.length <= TELEGRAM_PHOTO_CAPTION_LIMIT) {
            return full to false
        }
        val compact = buildString {
            append("📢 ")
            append(title.trim())
            append("\n🏷 ")
            append(category.trim())
            if (audience.isNotBlank()) {
                append(" • 👥 ")
                append(audience.trim())
            }
            if (actionNote.isNotBlank()) {
                append("\n📌 ")
                append(actionNote.trim())
            }
            append("\n\n⬇️ Full notice details below")
        }.take(TELEGRAM_PHOTO_CAPTION_LIMIT)
        return compact to true
    }

    companion object {
        const val TELEGRAM_PHOTO_CAPTION_LIMIT = 1024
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
    val items: List<McqItem>,
    val extractedConcepts: String = ""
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
    val firstMessageId: Long,
    val sentAsPhoto: Boolean = false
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
