package com.example.data

import android.util.Log
import com.example.model.McqItem
import com.example.model.NoticeCategory
import com.example.model.NoticeDraft
import com.example.model.QuizDifficulty
import com.example.model.QuizDraft
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiContentRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiContentRepository {

    private val noticeSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Clear, concise notice headline (max 90 chars)"),
            "category" to Schema.enumeration(
                values = listOf("Academic", "Exam", "Assignment", "Event", "Urgent"),
                description = "Notice category label"
            ),
            "audience" to Schema.string(description = "Intended student/group audience"),
            "body" to Schema.string(description = "Well-structured educational notice body ready for Telegram"),
            "actionNote" to Schema.string(description = "Optional deadline, venue, or next step")
        ),
        optionalProperties = listOf("actionNote")
    )

    private val mcqItemSchema = Schema.obj(
        properties = mapOf(
            "question" to Schema.string(
                description = "Clear MCQ question stem strictly under 260 characters for Telegram Polls"
            ),
            "options" to Schema.array(
                items = Schema.string(description = "Answer choice strictly under 90 characters"),
                description = "Exactly 4 distinct answer choices"
            ),
            "correctOptionIndex" to Schema.integer(
                description = "Zero-based index (0, 1, 2, or 3) of the single correct option"
            ),
            "explanation" to Schema.string(
                description = "Concise explanation of why the answer is correct, strictly under 180 characters"
            )
        )
    )

    private val quizSchema = Schema.obj(
        properties = mapOf(
            "topicTitle" to Schema.string(description = "Short topic title for admin review"),
            "questions" to Schema.array(
                items = mcqItemSchema,
                description = "List of generated educational MCQ items"
            )
        )
    )

    private val noticeInstruction = content {
        text(
            "You are Future Vision AI Manager, an academic notice drafter for educational Telegram groups. " +
                "Draft accurate, clear, student-friendly official notices without filler or markdown fences. " +
                "Keep the total notice concise (under 1,800 characters) and actionable."
        )
    }

    private val quizInstruction = content {
        text(
            "You are Future Vision AI Manager, an educational assessment designer for Telegram Quiz Polls. " +
                "Every question MUST be strictly under 260 characters. " +
                "Every question MUST have exactly 4 answer options, each strictly under 90 characters. " +
                "Every explanation MUST be strictly under 180 characters. " +
                "Ensure exactly one option is unambiguously correct and correctOptionIndex matches it (0-3)."
        )
    }

    private fun noticeConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = noticeSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun quizConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = quizSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryNoticeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = noticeConfig(ThinkingLevel.LOW),
            systemInstruction = noticeInstruction
        )
    }

    private val fallbackNoticeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = noticeConfig(ThinkingLevel.MINIMAL),
            systemInstruction = noticeInstruction
        )
    }

    private val primaryQuizModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = quizConfig(ThinkingLevel.LOW),
            systemInstruction = quizInstruction
        )
    }

    private val fallbackQuizModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = quizConfig(ThinkingLevel.MINIMAL),
            systemInstruction = quizInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out; failing over to fallback model.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary AI model hit transient error; failing over to fallback model.")
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateNotice(
        topic: String,
        category: NoticeCategory,
        audience: String
    ): NoticeDraft {
        val prompt = buildString {
            append("Draft an educational notice.\n")
            append("Category: ${category.label}\n")
            if (audience.isNotBlank()) {
                append("Target Audience: ${audience.trim()}\n")
            }
            append("Details / Prompt: ${topic.trim()}")
        }

        val jsonString = runWithFallback(primaryNoticeModel, fallbackNoticeModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty notice response.")
        }

        val json = JSONObject(jsonString)
        val title = json.getString("title").trim()
        val parsedCategory = json.optString("category", category.label).trim()
        val parsedAudience = json.optString("audience", audience.trim()).trim()
        val body = json.getString("body").trim()
        val actionNote = json.optString("actionNote", "").trim()

        if (title.isBlank() || body.isBlank()) {
            throw IllegalStateException("Generated notice was incomplete. Please refine your prompt.")
        }

        // Security policy: never log notice body or title.
        Log.i(TAG, "Ephemeral notice draft generated in memory.")
        return NoticeDraft(
            title = title,
            category = parsedCategory.ifBlank { category.label },
            audience = parsedAudience,
            body = body,
            actionNote = actionNote
        )
    }

    suspend fun generateQuiz(
        topic: String,
        difficulty: QuizDifficulty,
        questionCount: Int
    ): QuizDraft {
        val clampedCount = questionCount.coerceIn(1, 5)
        val prompt = buildString {
            append("Generate exactly $clampedCount multiple-choice quiz question(s).\n")
            append("Difficulty: ${difficulty.label}\n")
            append("Topic / Syllabus Focus: ${topic.trim()}\n")
            append("Remember Telegram Quiz Poll limits: question < 260 chars, 4 options each < 90 chars, explanation < 180 chars.")
        }

        val jsonString = runWithFallback(primaryQuizModel, fallbackQuizModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty MCQ response.")
        }

        val json = JSONObject(jsonString)
        val topicTitle = json.optString("topicTitle", topic.trim().take(60)).trim()
        val questionsArray = json.getJSONArray("questions")
        val items = buildList {
            for (i in 0 until questionsArray.length()) {
                val obj = questionsArray.getJSONObject(i)
                val qText = obj.getString("question").trim().take(300)
                val optsJson = obj.getJSONArray("options")
                val opts = (0 until optsJson.length())
                    .map { optsJson.getString(it).trim().take(100) }
                    .filter { it.isNotBlank() }
                    .take(10)
                val rawCorrect = obj.optInt("correctOptionIndex", 0)
                val validCorrect = if (rawCorrect in opts.indices) rawCorrect else 0
                val explanation = obj.optString("explanation", "").trim().take(200)
                if (qText.isNotBlank() && opts.size >= 2) {
                    add(
                        McqItem(
                            question = qText,
                            options = opts,
                            correctOptionIndex = validCorrect,
                            explanation = explanation
                        )
                    )
                }
            }
        }

        if (items.isEmpty()) {
            throw IllegalStateException("AI did not produce any valid MCQ questions. Please try again.")
        }

        // Security policy: never log quiz questions or answers.
        Log.i(TAG, "Ephemeral MCQ quiz draft generated in memory (${items.size} items).")
        return QuizDraft(
            topicTitle = topicTitle.ifBlank { "Educational Quiz" },
            items = items
        )
    }
}
