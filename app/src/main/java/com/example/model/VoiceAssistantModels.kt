package com.example.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class VoiceAvatarState(val statusLabel: String) {
    IDLE("Ready"),
    LISTENING("Listening…"),
    THINKING("Thinking…"),
    SPEAKING("Speaking…")
}

enum class AssistantActionType(val wireValue: String) {
    GENERATE_MCQ_QUIZ("generate_mcq_quiz"),
    DRAFT_NOTICE("draft_notice"),
    GENERATE_POSTER("generate_poster"),
    SEND_GALLERY("send_gallery"),
    GENERAL_CHAT("general_chat");

    companion object {
        fun fromWire(value: String): AssistantActionType =
            entries.firstOrNull { it.wireValue.equals(value.trim(), ignoreCase = true) }
                ?: GENERAL_CHAT
    }
}

enum class AttachedNoteKind(val label: String) {
    IMAGE("Image"),
    PDF("PDF"),
    TEXT("Text")
}

/**
 * Ephemeral notes attachment (Image, PDF, or Text) held strictly in RAM for the
 * Female AI Voice Avatar Assistant's one-shot notes-to-quiz/notice pipeline.
 */
data class AttachedAssistantNote(
    val kind: AttachedNoteKind,
    val displayName: String,
    val mimeType: String,
    val bytes: ByteArray? = null,
    val textContent: String = ""
) {
    val sizeSummary: String
        get() = when (kind) {
            AttachedNoteKind.TEXT -> "${textContent.length} chars"
            else -> SelectedGalleryMedia.formatFileSize(bytes?.size?.toLong() ?: 0L)
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AttachedAssistantNote) return false
        return kind == other.kind &&
            displayName == other.displayName &&
            mimeType == other.mimeType &&
            bytes.contentEquals(other.bytes) &&
            textContent == other.textContent
    }

    override fun hashCode(): Int {
        var result = kind.hashCode()
        result = 31 * result + displayName.hashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + (bytes?.contentHashCode() ?: 0)
        result = 31 * result + textContent.hashCode()
        return result
    }
}

data class AssistantParsedIntent(
    val action: AssistantActionType,
    val topic: String = "",
    val questionCount: Int = 5,
    val numberWise: Boolean = true,
    val shouldSchedule: Boolean = false,
    val scheduledTimeIsoIst: String? = null,
    val scheduledHour24: Int? = null,
    val scheduledMinute: Int? = null,
    val dayOffset: Int = 0,
    val spokenReply: String = ""
)

data class AssistantUiState(
    val isPanelOpen: Boolean = false,
    val isVoiceEnabled: Boolean = false,
    val hasGreetedThisSession: Boolean = false,
    val avatarState: VoiceAvatarState = VoiceAvatarState.IDLE,
    val userTranscript: String = "",
    val partialTranscript: String = "",
    val assistantReply: String = "",
    val statusNotice: String? = null,
    val errorMessage: String? = null,
    val attachedNote: AttachedAssistantNote? = null,
    val isLoadingNote: Boolean = false,
    val isProcessingCommand: Boolean = false,
    val isTtsReady: Boolean = false,
    val voiceLocaleUsed: String = ""
)

object AssistantDefaults {
    const val GREETING_HINGLISH =
        "Namaste Piyush sir, boliye abhi kya kar sakti hoon aapke liye?"
    val IST_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    /**
     * Resolves an IST schedule timestamp from structured intent fields.
     * Supports explicit ISO-8601 (`YYYY-MM-DDTHH:mm`) or `(hour24, minute, dayOffset)`.
     * If the parsed time for today is already in the past, automatically rolls forward 1 day.
     */
    fun resolveIstScheduleEpochMs(
        intent: AssistantParsedIntent,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Long? {
        if (!intent.shouldSchedule) return null

        val iso = intent.scheduledTimeIsoIst?.trim().orEmpty()
        if (iso.isNotBlank()) {
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mmXXX",
                "yyyy-MM-dd'T'HH:mm:ss",
                "yyyy-MM-dd'T'HH:mm"
            )
            for (pattern in patterns) {
                try {
                    val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                        if (!pattern.contains("X")) timeZone = IST_TIME_ZONE
                        isLenient = false
                    }
                    val parsed: Date? = fmt.parse(iso)
                    if (parsed != null) {
                        var candidate = parsed.time
                        if (candidate <= nowEpochMs + 15_000L && intent.scheduledHour24 == null) {
                            candidate += 24L * 60L * 60L * 1000L
                        }
                        if (candidate > nowEpochMs + 15_000L) {
                            return candidate
                        }
                    }
                } catch (_: Exception) {
                    // Try next format
                }
            }
        }

        val hour = intent.scheduledHour24
        if (hour != null && hour in 0..23) {
            val minute = (intent.scheduledMinute ?: 0).coerceIn(0, 59)
            val cal = Calendar.getInstance(IST_TIME_ZONE).apply {
                timeInMillis = nowEpochMs
                add(Calendar.DAY_OF_YEAR, intent.dayOffset.coerceIn(0, 30))
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (cal.timeInMillis <= nowEpochMs + 15_000L && intent.dayOffset == 0) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            return cal.timeInMillis
        }

        // Fallback when user asked to schedule without specifying an exact clock time: +5 minutes
        return nowEpochMs + 5L * 60L * 1000L
    }

    /**
     * Formats IST display label such as "6:00 PM" or "6:30" for Hinglish speech confirmation.
     */
    fun formatIstShortTime(epochMs: Long): String {
        val fmt = SimpleDateFormat("h:mm a", Locale.US).apply {
            timeZone = IST_TIME_ZONE
        }
        return fmt.format(Date(epochMs))
    }

    fun formatIstSpeechTime(epochMs: Long): String {
        val cal = Calendar.getInstance(IST_TIME_ZONE).apply { timeInMillis = epochMs }
        val hour12 = cal.get(Calendar.HOUR).let { if (it == 0) 12 else it }
        val min = cal.get(Calendar.MINUTE)
        return if (min == 0) "$hour12" else "$hour12:${min.toString().padStart(2, '0')}"
    }

    /**
     * Formats MCQ questions number-wise (`1. ...`, `2. ...`, `3. ...`) while respecting
     * Telegram's strict 300-character poll question limit and avoiding double-numbering.
     */
    fun formatMcqItemsNumberWise(items: List<McqItem>): List<McqItem> {
        val existingPrefixRegex = Regex("""^\d+[.)]\s*""")
        return items.mapIndexed { index, item ->
            val cleanQuestion = item.question.trim().replace(existingPrefixRegex, "")
            val prefix = "${index + 1}. "
            val numbered = (prefix + cleanQuestion).take(300)
            item.copy(question = numbered)
        }
    }
}
