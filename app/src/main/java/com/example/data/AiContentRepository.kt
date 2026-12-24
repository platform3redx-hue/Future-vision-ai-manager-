package com.example.data

import android.util.Base64
import android.util.Log
import com.example.model.GeneratedPoster
import com.example.model.McqItem
import com.example.model.NoticeCategory
import com.example.model.NoticeDraft
import com.example.model.QuizDifficulty
import com.example.model.QuizDraft
import com.example.model.QuizSourceImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

private const val TAG = "AiContentRepo"
private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_IMAGE_MODEL = "gemini-3.1-flash-image"
private const val FALLBACK_IMAGE_MODEL = "gemini-2.5-flash-image"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 45_000L

private class GeminiHttpException(
    val statusCode: Int,
    override val message: String
) : IOException(message)

class AiContentRepository {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * Zero disk cache and zero HTTP body logging so prompts, notice bodies,
     * quiz questions, and API keys are never persisted or logged.
     */
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(null)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun buildNoticeSchemaJson(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put("properties", JSONObject().apply {
            put("title", JSONObject().apply {
                put("type", "STRING")
                put("description", "Clear, concise notice headline (max 90 chars)")
            })
            put("category", JSONObject().apply {
                put("type", "STRING")
                put("enum", JSONArray(listOf("Academic", "Exam", "Assignment", "Event", "Urgent")))
                put("description", "Notice category label")
            })
            put("audience", JSONObject().apply {
                put("type", "STRING")
                put("description", "Intended student/group audience")
            })
            put("body", JSONObject().apply {
                put("type", "STRING")
                put("description", "Well-structured educational notice body ready for Telegram")
            })
            put("actionNote", JSONObject().apply {
                put("type", "STRING")
                put("description", "Optional deadline, venue, or next step")
            })
        })
        put("required", JSONArray(listOf("title", "category", "audience", "body")))
    }

    private fun buildQuizSchemaJson(): JSONObject = JSONObject().apply {
        val mcqItemSchema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("question", JSONObject().apply {
                    put("type", "STRING")
                    put("description", "Clear MCQ question stem strictly under 260 characters for Telegram Polls")
                })
                put("options", JSONObject().apply {
                    put("type", "ARRAY")
                    put("items", JSONObject().apply {
                        put("type", "STRING")
                        put("description", "Answer choice strictly under 90 characters")
                    })
                    put("description", "Exactly 4 distinct answer choices")
                })
                put("correctOptionIndex", JSONObject().apply {
                    put("type", "INTEGER")
                    put("description", "Zero-based index (0, 1, 2, or 3) of the single correct option")
                })
                put("explanation", JSONObject().apply {
                    put("type", "STRING")
                    put("description", "Concise explanation of why the answer is correct, strictly under 180 characters")
                })
            })
            put("required", JSONArray(listOf("question", "options", "correctOptionIndex", "explanation")))
        }

        put("type", "OBJECT")
        put("properties", JSONObject().apply {
            put("topicTitle", JSONObject().apply {
                put("type", "STRING")
                put("description", "Short topic title for admin review")
            })
            put("extractedConcepts", JSONObject().apply {
                put("type", "STRING")
                put("description", "Brief 1-3 sentence summary of key educational concepts extracted from the image or prompt")
            })
            put("questions", JSONObject().apply {
                put("type", "ARRAY")
                put("items", mcqItemSchema)
                put("description", "List of generated educational MCQ items")
            })
        })
        put("required", JSONArray(listOf("topicTitle", "questions")))
    }

    private fun buildRequestPayload(
        systemInstruction: String,
        userPrompt: String,
        schema: JSONObject,
        maxOutputTokens: Int,
        thinkingLevel: String
    ): JSONObject = JSONObject().apply {
        put("systemInstruction", JSONObject().apply {
            put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
        })
        put("contents", JSONArray().put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
        }))
        put("generationConfig", JSONObject().apply {
            put("responseMimeType", "application/json")
            put("responseSchema", schema)
            put("maxOutputTokens", maxOutputTokens)
            put("thinkingConfig", JSONObject().apply {
                put("thinkingLevel", thinkingLevel)
            })
        })
    }

    private suspend fun executeGeminiRequest(
        modelName: String,
        payload: JSONObject
    ): String = withContext(Dispatchers.IO) {
        val apiKey = GeminiConfig.apiKey()
        val request = Request.Builder()
            .url("$GEMINI_BASE_URL/$modelName:generateContent")
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val apiError = try {
                    JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                } catch (_: Exception) {
                    ""
                }
                val safeMessage = GeminiConfig.redactSensitive(apiError)
                    .ifBlank { "Gemini API request failed with HTTP ${response.code}." }
                throw GeminiHttpException(response.code, safeMessage)
            }

            val json = JSONObject(rawBody)
            val candidates = json.optJSONArray("candidates")
                ?: throw IllegalStateException("Gemini returned no candidates.")
            if (candidates.length() == 0) {
                throw IllegalStateException("Gemini returned an empty candidate list.")
            }
            val parts = candidates.getJSONObject(0)
                .optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw IllegalStateException("Gemini returned no response parts.")

            val textBuilder = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.getJSONObject(i)
                if (!part.optBoolean("thought", false) && part.has("text")) {
                    textBuilder.append(part.optString("text"))
                }
            }
            textBuilder.toString()
        }
    }

    private fun isTransientFailure(e: Exception): Boolean = when (e) {
        is SocketTimeoutException -> true
        is GeminiHttpException -> e.statusCode in setOf(429, 503, 504)
        else -> false
    }

    private fun buildMultimodalPayload(
        systemInstruction: String,
        userPrompt: String,
        imageBytes: ByteArray,
        mimeType: String,
        schema: JSONObject,
        maxOutputTokens: Int,
        thinkingLevel: String
    ): JSONObject = JSONObject().apply {
        val base64 = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
        put("systemInstruction", JSONObject().apply {
            put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
        })
        put("contents", JSONArray().put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().apply {
                put(JSONObject().put("text", userPrompt))
                put(JSONObject().put("inlineData", JSONObject().apply {
                    put("mimeType", mimeType)
                    put("data", base64)
                }))
            })
        }))
        put("generationConfig", JSONObject().apply {
            put("responseMimeType", "application/json")
            put("responseSchema", schema)
            put("maxOutputTokens", maxOutputTokens)
            put("thinkingConfig", JSONObject().apply {
                put("thinkingLevel", thinkingLevel)
            })
        })
    }

    private suspend fun executePayloadsWithFallback(
        primaryPayload: JSONObject,
        fallbackPayload: JSONObject
    ): String {
        if (!GeminiConfig.isConfigured()) {
            throw IllegalStateException(
                "GEMINI_API_KEY is not configured. Add it in the AI Studio Secrets panel and rebuild."
            )
        }

        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                executeGeminiRequest(PRIMARY_MODEL, primaryPayload)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini model timed out; failing over to fallback.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary Gemini model hit transient error; failing over to fallback.")
        }

        return withTimeout(FALLBACK_TIMEOUT_MS) {
            executeGeminiRequest(FALLBACK_MODEL, fallbackPayload)
        }
    }

    private suspend fun generateJsonWithFallback(
        systemInstruction: String,
        userPrompt: String,
        schema: JSONObject,
        maxOutputTokens: Int
    ): String {
        val primaryPayload = buildRequestPayload(
            systemInstruction = systemInstruction,
            userPrompt = userPrompt,
            schema = schema,
            maxOutputTokens = maxOutputTokens,
            thinkingLevel = "LOW"
        )
        val fallbackPayload = buildRequestPayload(
            systemInstruction = systemInstruction,
            userPrompt = userPrompt,
            schema = schema,
            maxOutputTokens = maxOutputTokens,
            thinkingLevel = "MINIMAL"
        )
        return executePayloadsWithFallback(primaryPayload, fallbackPayload)
    }

    suspend fun generateNotice(
        topic: String,
        category: NoticeCategory,
        audience: String
    ): NoticeDraft {
        val instruction = "You are Future Vision AI Manager, an academic notice drafter for educational Telegram groups. " +
            "Draft accurate, clear, student-friendly official notices without filler or markdown fences. " +
            "Keep the total notice concise (under 1,800 characters) and actionable."

        val prompt = buildString {
            append("Draft an educational notice.\n")
            append("Category: ${category.label}\n")
            if (audience.isNotBlank()) {
                append("Target Audience: ${audience.trim()}\n")
            }
            append("Details / Prompt: ${topic.trim()}")
        }

        val jsonString = generateJsonWithFallback(
            systemInstruction = instruction,
            userPrompt = prompt,
            schema = buildNoticeSchemaJson(),
            maxOutputTokens = 4096
        )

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
        val instruction = "You are Future Vision AI Manager, an educational assessment designer for Telegram Quiz Polls. " +
            "Every question MUST be strictly under 260 characters. " +
            "Every question MUST have exactly 4 answer options, each strictly under 90 characters. " +
            "Every explanation MUST be strictly under 180 characters. " +
            "Ensure exactly one option is unambiguously correct and correctOptionIndex matches it (0-3)."

        val prompt = buildString {
            append("Generate exactly $clampedCount multiple-choice quiz question(s).\n")
            append("Difficulty: ${difficulty.label}\n")
            append("Topic / Syllabus Focus: ${topic.trim()}\n")
            append("Remember Telegram Quiz Poll limits: question < 260 chars, 4 options each < 90 chars, explanation < 180 chars.")
        }

        val jsonString = generateJsonWithFallback(
            systemInstruction = instruction,
            userPrompt = prompt,
            schema = buildQuizSchemaJson(),
            maxOutputTokens = 8192
        )

        return parseQuizDraftJson(
            jsonString = jsonString,
            fallbackTitle = topic.trim().take(60)
        )
    }

    /**
     * Multimodal Image-to-MCQ pipeline: uses Gemini Vision OCR to read text, diagrams, or handwritten
     * notes from the uploaded image, summarizes key concepts, and creates Telegram-ready Quiz Polls.
     */
    suspend fun generateQuizFromImage(
        sourceImage: QuizSourceImage,
        optionalFocusPrompt: String,
        difficulty: QuizDifficulty,
        questionCount: Int
    ): QuizDraft {
        if (sourceImage.imageBytes.isEmpty()) {
            throw IllegalArgumentException("Selected image is empty. Please upload another JPEG or PNG.")
        }
        val clampedCount = questionCount.coerceIn(1, 5)
        val instruction = "You are Future Vision AI Manager, an expert OCR vision reader and educational assessment designer for Telegram Quiz Polls. " +
            "First read all visible text, formulas, diagrams, and notes in the image accurately. " +
            "Summarize the key educational concepts in extractedConcepts (1-3 concise sentences). " +
            "Then generate exactly $clampedCount multiple-choice quiz question(s) grounded ONLY in the content extracted from the image. " +
            "Every question MUST be strictly under 260 characters. " +
            "Every question MUST have exactly 4 answer options, each strictly under 90 characters. " +
            "Every explanation MUST be strictly under 180 characters. " +
            "Ensure exactly one option is unambiguously correct and correctOptionIndex matches it (0-3)."

        val prompt = buildString {
            append("Extract text and key educational concepts from this image and create exactly $clampedCount MCQ quiz question(s).\n")
            append("Difficulty: ${difficulty.label}\n")
            if (optionalFocusPrompt.isNotBlank()) {
                append("Additional admin focus instructions: ${optionalFocusPrompt.trim()}\n")
            }
            append("Remember Telegram Quiz Poll limits: question < 260 chars, 4 options each < 90 chars, explanation < 180 chars.")
        }

        val schema = buildQuizSchemaJson()
        val primaryPayload = buildMultimodalPayload(
            systemInstruction = instruction,
            userPrompt = prompt,
            imageBytes = sourceImage.imageBytes,
            mimeType = sourceImage.mimeType,
            schema = schema,
            maxOutputTokens = 8192,
            thinkingLevel = "LOW"
        )
        val fallbackPayload = buildMultimodalPayload(
            systemInstruction = instruction,
            userPrompt = prompt,
            imageBytes = sourceImage.imageBytes,
            mimeType = sourceImage.mimeType,
            schema = schema,
            maxOutputTokens = 8192,
            thinkingLevel = "MINIMAL"
        )

        val jsonString = executePayloadsWithFallback(primaryPayload, fallbackPayload)
        Log.i(TAG, "Image-to-MCQ draft extracted and generated in memory.")
        return parseQuizDraftJson(
            jsonString = jsonString,
            fallbackTitle = optionalFocusPrompt.trim().take(60).ifBlank { "Image Quiz" }
        )
    }

    private fun parseQuizDraftJson(
        jsonString: String,
        fallbackTitle: String
    ): QuizDraft {
        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty MCQ response.")
        }

        val json = JSONObject(jsonString)
        val topicTitle = json.optString("topicTitle", fallbackTitle).trim()
        val extractedConcepts = json.optString("extractedConcepts", "").trim()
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

        // Security policy: never log quiz questions, answers, or OCR text.
        Log.i(TAG, "Ephemeral MCQ quiz draft generated in memory (${items.size} items).")
        return QuizDraft(
            topicTitle = topicTitle.ifBlank { "Educational Quiz" },
            items = items,
            extractedConcepts = extractedConcepts
        )
    }

    /**
     * Generates a visual notice poster strictly in RAM via Gemini native image generation.
     * Uses GEMINI_API_KEY from BuildConfig with automatic fallback across image models.
     */
    suspend fun generatePoster(
        prompt: String,
        noticeTitleHint: String = "",
        categoryHint: String = ""
    ): GeneratedPoster {
        if (!GeminiConfig.isConfigured()) {
            throw IllegalStateException(
                "GEMINI_API_KEY is not configured. Add it in the AI Studio Secrets panel and rebuild."
            )
        }
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) {
            throw IllegalArgumentException("Please enter an AI Poster Prompt first.")
        }

        val enrichedPrompt = buildString {
            append("Design a polished, high-contrast, modern educational announcement poster suitable for sharing in a student Telegram group. ")
            append("Use a clean vertical portrait layout, balanced whitespace, refined royal blue, cyan, and gold accents unless the prompt specifies another palette, and sharp readable typography. ")
            if (categoryHint.isNotBlank()) {
                append("Announcement category: ${categoryHint.trim()}. ")
            }
            if (noticeTitleHint.isNotBlank()) {
                append("Headline context: ${noticeTitleHint.trim()}. ")
            }
            append("Creative direction from admin: ")
            append(cleanPrompt)
        }

        val payload = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", enrichedPrompt)))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray(listOf("TEXT", "IMAGE")))
                put("imageConfig", JSONObject().apply {
                    put("aspectRatio", "3:4")
                })
            })
        }

        val models = listOf(PRIMARY_IMAGE_MODEL, FALLBACK_IMAGE_MODEL)
        var lastError: Exception? = null

        for ((idx, modelName) in models.withIndex()) {
            try {
                val poster = withTimeout(IMAGE_TIMEOUT_MS) {
                    executeImageGenerationRequest(modelName, payload, cleanPrompt)
                }
                Log.i(TAG, "Ephemeral notice poster generated in memory via $modelName.")
                return poster
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = IllegalStateException("AI poster generation timed out.")
                if (idx < models.lastIndex) {
                    Log.w(TAG, "Image model $modelName timed out; trying fallback.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiHttpException) {
                lastError = e
                val canFallback = e.statusCode in setOf(404, 429, 500, 503, 504)
                if (!canFallback || idx == models.lastIndex) {
                    throw e
                }
                Log.w(TAG, "Image model $modelName returned HTTP ${e.statusCode}; trying fallback.")
            } catch (e: Exception) {
                lastError = e
                if (idx == models.lastIndex) {
                    throw e
                }
            }
        }

        throw lastError ?: IllegalStateException("Unable to generate poster image. Please retry.")
    }

    private suspend fun executeImageGenerationRequest(
        modelName: String,
        payload: JSONObject,
        originalPrompt: String
    ): GeneratedPoster = withContext(Dispatchers.IO) {
        val apiKey = GeminiConfig.apiKey()
        val request = Request.Builder()
            .url("$GEMINI_BASE_URL/$modelName:generateContent")
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val apiError = try {
                    JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                } catch (_: Exception) {
                    ""
                }
                val safeMessage = GeminiConfig.redactSensitive(apiError)
                    .ifBlank { "AI poster generation failed with HTTP ${response.code}." }
                throw GeminiHttpException(response.code, safeMessage)
            }

            val json = JSONObject(rawBody)
            val candidates = json.optJSONArray("candidates")
                ?: throw IllegalStateException("Gemini returned no image candidates.")
            if (candidates.length() == 0) {
                throw IllegalStateException("Gemini returned an empty image candidate list.")
            }

            val parts = candidates.getJSONObject(0)
                .optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw IllegalStateException("Gemini returned no image response parts.")

            for (i in 0 until parts.length()) {
                val part = parts.getJSONObject(i)
                val inlineData = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
                if (inlineData != null) {
                    val mimeType = inlineData.optString("mimeType")
                        .ifBlank { inlineData.optString("mime_type") }
                        .ifBlank { "image/jpeg" }
                    val base64Data = inlineData.optString("data")
                    if (base64Data.isNotBlank()) {
                        val bytes = Base64.decode(base64Data, Base64.DEFAULT)
                        if (bytes.isNotEmpty()) {
                            return@withContext GeneratedPoster(
                                imageBytes = bytes,
                                mimeType = mimeType,
                                prompt = originalPrompt
                            )
                        }
                    }
                }
            }

            throw IllegalStateException(
                "No image was returned for that prompt. Try describing the visual poster scene more clearly."
            )
        }
    }
}
