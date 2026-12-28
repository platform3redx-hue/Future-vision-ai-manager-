package com.example.model

enum class ContentType(val label: String) {
    NOTICE("Notice"),
    MCQ_QUIZ("MCQ Quiz"),
    GALLERY_MEDIA("Gallery")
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
 * Current Gemini image-capable models selectable inside the AI Poster Generator.
 * Avoids any hardcoded preview-only model lock-in.
 */
enum class PosterImageModel(
    val modelId: String,
    val displayName: String,
    val shortHint: String
) {
    GEMINI_3_1_FLASH_IMAGE(
        modelId = "gemini-3.1-flash-image",
        displayName = "Gemini 3.1 Flash Image",
        shortHint = "Fast & balanced (Recommended)"
    ),
    GEMINI_3_PRO_IMAGE(
        modelId = "gemini-3-pro-image",
        displayName = "Gemini 3 Pro Image",
        shortHint = "Highest detail & crisp text"
    ),
    GEMINI_2_5_FLASH_IMAGE(
        modelId = "gemini-2.5-flash-image",
        displayName = "Gemini 2.5 Flash Image",
        shortHint = "Stable production fallback"
    );

    fun fallbackCandidates(): List<PosterImageModel> =
        entries.filter { it != this }
}

/**
 * Structured, UI-safe error payload for AI Poster generation.
 * Never exposes raw JSON dumps or stack traces in the UI.
 */
data class PosterErrorInfo(
    val modelName: String,
    val reason: String,
    val isQuotaOrRateLimit: Boolean = false,
    val retryAfterSeconds: Int? = null,
    val retryUntilEpochMs: Long? = null,
    val suggestedFallbackModel: PosterImageModel? = null
) {
    companion object {
        const val RATE_LIMIT_DASHBOARD_URL = "https://aistudio.google.com/rate-limit"
        const val RATE_LIMIT_DOCS_URL = "https://aistudio.google.com/docs/rate-limits"
    }
}

/**
 * Ephemeral AI-generated poster held strictly in RAM for Notice broadcasts.
 * Never written to disk, database, or cache.
 */
data class GeneratedPoster(
    val imageBytes: ByteArray,
    val mimeType: String = "image/jpeg",
    val prompt: String = "",
    val modelUsed: String = PosterImageModel.GEMINI_3_1_FLASH_IMAGE.modelId,
    val providerLabel: String = "Gemini"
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
            prompt == other.prompt &&
            modelUsed == other.modelUsed &&
            providerLabel == other.providerLabel
    }

    override fun hashCode(): Int {
        var result = imageBytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + prompt.hashCode()
        result = 31 * result + modelUsed.hashCode()
        result = 31 * result + providerLabel.hashCode()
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
    val displayName: String = "Selected image",
    val id: String = java.util.UUID.randomUUID().toString(),
    val originalSizeBytes: Long = imageBytes.size.toLong()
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

enum class QuizPublishMode(val label: String, val shortHint: String) {
    NATIVE_POLLS("Quiz Polls", "Interactive Telegram polls (tracks student names)"),
    FORMATTED_MESSAGES("Formatted Text", "Numbered MCQ messages split safely <= 4096 chars"),
    POLLS_AND_KEY("Polls + Answer Key", "Interactive polls plus a clean numbered answer-key message")
}

enum class QuizItemSendStatus(val label: String) {
    PENDING("Pending"),
    SENDING("Sending"),
    SENT("Sent"),
    FAILED("Failed")
}

enum class NotesBatchStatus(val label: String) {
    PENDING("Pending"),
    PROCESSING("Processing"),
    DONE("Done"),
    FAILED("Failed")
}

data class NotesBatchRecord(
    val batchIndex: Int,
    val images: List<QuizSourceImage>,
    val status: NotesBatchStatus = NotesBatchStatus.PENDING,
    val extractedCount: Int = 0,
    val errorMessage: String = ""
)

data class NotesBatchProgress(
    val completedBatches: Int,
    val totalBatches: Int,
    val currentBatchLabel: String = "",
    val failedCount: Int = 0,
    val questionsReadyCount: Int = 0,
    val isStreaming: Boolean = false
)

enum class GalleryMediaKind(val label: String, val maxBytes: Long, val maxLabel: String) {
    PHOTO("Photo", 100L * 1024L * 1024L, "100 MB"),
    VIDEO("Video", 300L * 1024L * 1024L, "300 MB");

    companion object {
        const val STANDARD_PHOTO_LIMIT_BYTES = 10L * 1024L * 1024L
        const val STANDARD_CLOUD_BOT_LIMIT_BYTES = 50L * 1024L * 1024L
    }
}

enum class GalleryPhotoSendMode(val label: String) {
    AUTO_COMPRESS_PHOTO("Auto-Compress (sendPhoto)"),
    SEND_AS_DOCUMENT("Uncompressed (sendDocument)")
}

data class SelectedGalleryMedia(
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val kind: GalleryMediaKind
) {
    val fileExtension: String
        get() = when {
            mimeType.contains("png", ignoreCase = true) -> "png"
            mimeType.contains("webp", ignoreCase = true) -> "webp"
            mimeType.contains("quicktime", ignoreCase = true) -> "mov"
            mimeType.contains("webm", ignoreCase = true) -> "webm"
            mimeType.contains("mp4", ignoreCase = true) -> "mp4"
            kind == GalleryMediaKind.VIDEO -> "mp4"
            else -> "jpg"
        }

    val formattedSize: String
        get() = formatFileSize(sizeBytes)

    companion object {
        val ALLOWED_PHOTO_MIMES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")
        val ALLOWED_VIDEO_MIMES = setOf("video/mp4", "video/quicktime", "video/webm")

        fun formatFileSize(bytes: Long): String {
            if (bytes <= 0L) return "Unknown size"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            return if (mb >= 1.0) {
                String.format("%.1f MB", mb)
            } else {
                String.format("%.0f KB", kb.coerceAtLeast(1.0))
            }
        }
    }
}

data class GalleryMediaDraft(
    val media: SelectedGalleryMedia,
    val caption: String = "",
    val photoSendMode: GalleryPhotoSendMode = GalleryPhotoSendMode.AUTO_COMPRESS_PHOTO
)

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
        val publishedItemIndices: Set<Int> = emptySet(),
        val publishMode: QuizPublishMode = QuizPublishMode.NATIVE_POLLS,
        val itemStatuses: Map<Int, QuizItemSendStatus> = emptyMap(),
        val itemErrors: Map<Int, String> = emptyMap(),
        val failedBatches: List<NotesBatchRecord> = emptyList(),
        val isRetryingBatch: Boolean = false,
        val liveBatchProgress: NotesBatchProgress? = null
    ) : EphemeralDraft {
        fun statusOf(index: Int): QuizItemSendStatus = when {
            index in publishedItemIndices -> QuizItemSendStatus.SENT
            else -> itemStatuses[index] ?: QuizItemSendStatus.PENDING
        }

        val failedItemIndices: Set<Int>
            get() = itemStatuses.filterValues { it == QuizItemSendStatus.FAILED }.keys - publishedItemIndices
    }
    data class GalleryMedia(val draft: GalleryMediaDraft) : EphemeralDraft
}

data class PublishReceipt(
    val contentType: ContentType,
    val postedCount: Int,
    val firstMessageId: Long,
    val sentAsPhoto: Boolean = false,
    val sentAsVideo: Boolean = false,
    val sentAsDocument: Boolean = false
)

sealed interface WorkflowStage {
    data object Compose : WorkflowStage
    data class Generating(
        val contentType: ContentType,
        val batchProgress: NotesBatchProgress? = null
    ) : WorkflowStage
    data class TemporaryPreview(val draft: EphemeralDraft) : WorkflowStage
    data class AdminApproval(
        val draft: EphemeralDraft,
        val adminConfirmed: Boolean = false
    ) : WorkflowStage
    data class Publishing(
        val draft: EphemeralDraft,
        val currentStepIndex: Int,
        val totalSteps: Int,
        val uploadProgress: Float? = null
    ) : WorkflowStage
    data class PublishFailed(
        val draft: EphemeralDraft,
        val errorMessage: String
    ) : WorkflowStage
    data class PublishedAndCleared(val receipt: PublishReceipt) : WorkflowStage
}
