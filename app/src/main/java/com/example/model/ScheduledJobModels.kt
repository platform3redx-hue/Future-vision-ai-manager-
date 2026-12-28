package com.example.model

import com.squareup.moshi.JsonClass

enum class ScheduledJobStatus(val label: String) {
    SCHEDULED("Scheduled"),
    SENDING("Sending"),
    SENT("Sent"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

enum class ScheduledJobType(val label: String) {
    NOTICE("Notice"),
    MCQ_QUIZ("MCQ Quiz"),
    AI_POSTER("AI Poster"),
    GALLERY_MEDIA("Gallery Media")
}

@JsonClass(generateAdapter = true)
data class ScheduledMcqItemPayload(
    val question: String,
    val options: List<String>,
    val correctOptionIndex: Int,
    val explanation: String
)

/**
 * Persisted record for the per-section Scheduled Auto-Upload Queue.
 * Only populated when the admin explicitly schedules a job; immediate drafts remain RAM-only.
 */
@JsonClass(generateAdapter = true)
data class ScheduledJobRecord(
    val id: String,
    val type: ScheduledJobType,
    val title: String,
    val targetChatId: String,
    val scheduledAtEpochMs: Long,
    val autoSendSkipApproval: Boolean = true,
    val status: ScheduledJobStatus = ScheduledJobStatus.SCHEDULED,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val lastError: String = "",
    val postedMessageId: Long? = null,
    val webhookDispatched: Boolean = false,
    // Notice fields
    val noticeTitle: String = "",
    val noticeCategory: String = "",
    val noticeAudience: String = "",
    val noticeBody: String = "",
    val noticeActionNote: String = "",
    // Quiz fields
    val quizTopicTitle: String = "",
    val quizItems: List<ScheduledMcqItemPayload> = emptyList(),
    val quizPublishMode: String = QuizPublishMode.NATIVE_POLLS.name,
    // Poster fields (base64 JPEG/PNG kept compact for DataStore safety)
    val posterBase64: String? = null,
    val posterMimeType: String = "image/jpeg",
    val posterCaption: String = "",
    // Gallery Media fields
    val galleryUriString: String = "",
    val galleryDisplayName: String = "",
    val galleryMimeType: String = "",
    val gallerySizeBytes: Long = 0L,
    val galleryIsVideo: Boolean = false,
    val galleryCaption: String = "",
    val gallerySendMode: String = GalleryPhotoSendMode.AUTO_COMPRESS_PHOTO.name
)
