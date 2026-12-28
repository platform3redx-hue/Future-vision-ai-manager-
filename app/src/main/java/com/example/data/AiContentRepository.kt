package com.example.data

import android.util.Base64
import android.util.Log
import com.example.model.AssistantActionType
import com.example.model.AssistantDefaults
import com.example.model.AssistantParsedIntent
import com.example.model.AttachedAssistantNote
import com.example.model.AttachedNoteKind
import com.example.model.GeneratedPoster
import com.example.model.McqItem
import com.example.model.NoticeCategory
import com.example.model.NoticeDraft
import com.example.model.PosterErrorInfo
import com.example.model.PosterImageModel
import com.example.model.QuizDifficulty
import com.example.model.QuizDraft
import com.example.model.QuizSourceImage
import com.example.model.NotesBatchProgress
import com.example.model.NotesBatchRecord
import com.example.model.NotesBatchStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "AiContentRepo"
private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private const val GROQ_CHAT_URL = "https://api.groq.com/openai/v1/chat/completions"
private const val OPENROUTER_CHAT_URL = "https://openrouter.ai/api/v1/chat/completions"
private const val GROQ_FREE_MODEL = "llama-3.3-70b-versatile"
private const val OPENROUTER_FREE_MODEL = "meta-llama/llama-3.3-70b-instruct:free"
private const val OPENROUTER_FALLBACK_FREE_MODEL = "google/gemini-2.0-flash-exp:free"
private const val PRIMARY_MODEL = "gemini-3.5-flash-lite"
private const val FALLBACK_MODEL = "gemini-4-hydrogen"
private const val PRIMARY_TIMEOUT_MS = 15_000L
private const val FALLBACK_TIMEOUT_MS = 15_000L
private const val IMAGE_TIMEOUT_MS = 45_000L

data class GeminiModelOption(
    val modelId: String,
    val label: String,
    val subtitle: String
)

enum class GeminiKeyState {
    ACTIVE,
    COOLDOWN,
    INVALID
}

data class GeminiKeyStatusInfo(
    val state: GeminiKeyState,
    val cooldownUntilMs: Long = 0L,
    val reason: String = ""
) {
    fun formatBadge(nowMs: Long = System.currentTimeMillis()): String = when (state) {
        GeminiKeyState.ACTIVE -> "Active"
        GeminiKeyState.INVALID -> "Invalid"
        GeminiKeyState.COOLDOWN -> {
            val remainingSec = ((cooldownUntilMs - nowMs) / 1000L).coerceAtLeast(0L)
            if (remainingSec <= 0L) {
                "Active"
            } else {
                val hours = remainingSec / 3600L
                val minutes = (remainingSec % 3600L) / 60L
                val seconds = remainingSec % 60L
                when {
                    hours > 0L -> "Cooldown ${hours}h ${minutes}m"
                    minutes > 0L -> "Cooldown ${minutes}m ${seconds}s"
                    else -> "Cooldown ${seconds}s"
                }
            }
        }
    }

    fun isCoolingDown(nowMs: Long = System.currentTimeMillis()): Boolean =
        state == GeminiKeyState.COOLDOWN && cooldownUntilMs > nowMs
}

data class BatchedQuizGenerationResult(
    val draft: QuizDraft,
    val succeededBatchCount: Int,
    val failedBatches: List<NotesBatchRecord>
)

data class GeminiSpeedCheckResult(
    val modelUsed: String,
    val latencyMs: Long,
    val activeKeyCount: Int,
    val providerBadge: String = "Gemini #1"
)

private class GeminiHttpException(
    val statusCode: Int,
    override val message: String,
    val rawErrorBody: String = ""
) : IOException(message)

class PosterGenerationException(
    val errorInfo: PosterErrorInfo
) : IllegalStateException(errorInfo.reason)

class AiContentRepository {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * Shared keep-alive connection pool + high-concurrency Dispatcher (no 5-per-host bottleneck)
     * with zero disk cache and zero body logging.
     * fastOkHttpClient enforces strict low-latency timeouts for text/OCR/MCQ requests;
     * okHttpClient allows longer generation windows for image poster providers.
     */
    private val sharedConnectionPool = ConnectionPool(12, 5, TimeUnit.MINUTES)
    private val sharedDispatcher = Dispatcher().apply {
        maxRequests = 32
        maxRequestsPerHost = 16
    }

    private val fastOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(null)
        .dispatcher(sharedDispatcher)
        .connectionPool(sharedConnectionPool)
        .retryOnConnectionFailure(true)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(16, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    private val okHttpClient: OkHttpClient = fastOkHttpClient.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(50, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    /**
     * Pre-warms DNS and TLS connection to Gemini API in the background so the very first
     * Notice, MCQ, Voice, or Poster tap avoids cold-start handshake latency.
     */
    fun prewarmConnection() {
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/")
            .head()
            .build()
        fastOkHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = Unit
            override fun onResponse(call: Call, response: Response) {
                response.close()
            }
        })
    }

    private val _lastProviderBadge = MutableStateFlow("")
    val lastProviderBadge: StateFlow<String> = _lastProviderBadge.asStateFlow()

    private val _keyStatusesVersion = MutableStateFlow(0L)
    val keyStatusesVersion: StateFlow<Long> = _keyStatusesVersion.asStateFlow()

    private fun recordProviderBadge(badge: String) {
        if (badge.isNotBlank()) {
            _lastProviderBadge.value = badge
        }
    }

    private fun notifyKeyStatusesChanged() {
        _keyStatusesVersion.value = System.currentTimeMillis()
    }

    fun getKeyStatusSnapshot(allKeys: List<String>, nowMs: Long = System.currentTimeMillis()): Map<String, GeminiKeyStatusInfo> {
        val result = linkedMapOf<String, GeminiKeyStatusInfo>()
        allKeys.forEach { key ->
            val fp = keyFingerprint(key)
            val entry = keyStatusByFingerprint[fp]
            result[fp] = when {
                entry == null -> GeminiKeyStatusInfo(GeminiKeyState.ACTIVE)
                entry.state == GeminiKeyState.COOLDOWN && entry.cooldownUntilMs <= nowMs -> {
                    keyStatusByFingerprint.remove(fp)
                    GeminiKeyStatusInfo(GeminiKeyState.ACTIVE)
                }
                else -> entry
            }
        }
        return result
    }

    fun clearHealthCache() {
        slotCooldownUntilMs.clear()
        keyStatusByFingerprint.clear()
        preferredFastModel.set(null)
        notifyKeyStatusesChanged()
    }

    /**
     * Tests one specific Gemini API key directly against [modelId] so every key in the
     * pool displays a live Active / Cooldown / Invalid status pill.
     */
    suspend fun testSingleGeminiKey(
        apiKey: String,
        modelId: String = PRIMARY_MODEL
    ): GeminiSpeedCheckResult {
        val cleanKey = apiKey.trim()
        val cleanModel = modelId.trim().ifBlank { PRIMARY_MODEL }
        if (cleanKey.isBlank()) {
            throw IllegalArgumentException("Key is empty.")
        }
        val pingSchema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("ok", JSONObject().put("type", "BOOLEAN"))
            })
            put("required", JSONArray(listOf("ok")))
        }
        val pingPayload = buildRequestPayload(
            systemInstruction = "Return {\"ok\":true}.",
            userPrompt = "ping",
            schema = pingSchema,
            maxOutputTokens = 32,
            thinkingLevel = "MINIMAL"
        )
        val fp = keyFingerprint(cleanKey)
        val startedMs = System.currentTimeMillis()
        try {
            val text = try {
                withTimeout(10_000L) {
                    executeGeminiRequest(cleanModel, pingPayload, apiKeyOverride = cleanKey)
                }
            } catch (e: GeminiHttpException) {
                val lower = e.message.lowercase()
                if (e.statusCode == 400 && ("thinking" in lower || "unknown name" in lower || "invalid argument" in lower)) {
                    withTimeout(10_000L) {
                        executeGeminiRequest(cleanModel, stripThinkingConfig(pingPayload), apiKeyOverride = cleanKey)
                    }
                } else {
                    throw e
                }
            }
            if (text.isBlank()) {
                throw IllegalStateException("Empty ping response.")
            }
            val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L)
            markSlotHealthy(cleanModel, cleanKey)
            keyStatusByFingerprint[fp] = GeminiKeyStatusInfo(GeminiKeyState.ACTIVE)
            notifyKeyStatusesChanged()
            return GeminiSpeedCheckResult(
                modelUsed = cleanModel,
                latencyMs = elapsedMs,
                activeKeyCount = 1,
                providerBadge = "Gemini"
            )
        } catch (e: GeminiHttpException) {
            val lower = e.message.lowercase()
            val nowMs = System.currentTimeMillis()
            when {
                e.statusCode in setOf(401, 403) -> {
                    keyStatusByFingerprint[fp] = GeminiKeyStatusInfo(
                        state = GeminiKeyState.INVALID,
                        reason = "Invalid or unauthorized key"
                    )
                }
                e.statusCode == 429 || "resource_exhausted" in lower || "quota" in lower -> {
                    val cooldownMs = parseRetryCooldownMs(e.rawErrorBody, e.message)
                    keyStatusByFingerprint[fp] = GeminiKeyStatusInfo(
                        state = GeminiKeyState.COOLDOWN,
                        cooldownUntilMs = nowMs + cooldownMs,
                        reason = "Quota / rate limit reached"
                    )
                }
            }
            notifyKeyStatusesChanged()
            throw IllegalStateException(
                redactAllKeys(e.message, listOf(cleanKey))
                    .ifBlank { "HTTP ${e.statusCode}" }
            )
        } catch (e: TimeoutCancellationException) {
            throw IllegalStateException("Timed out after 10s.")
        }
    }

    /**
     * Sends a tiny 1-token JSON ping to confirm the active Gemini API key pool works
     * and measure live round-trip latency while warming the TLS pool and fastest model hint.
     */
    suspend fun verifyApiKeySpeed(
        extraGeminiKeys: List<String> = emptyList(),
        preferredModelId: String = PRIMARY_MODEL
    ): GeminiSpeedCheckResult {
        clearHealthCache()
        val keyPool = buildGeminiKeyPool(extraGeminiKeys)
        if (keyPool.isEmpty()) {
            throw IllegalStateException("GEMINI_API_KEY is missing. Add it in AI Studio Secrets or Settings.")
        }
        val pingSchema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("ok", JSONObject().put("type", "BOOLEAN"))
            })
            put("required", JSONArray(listOf("ok")))
        }
        val pingPayload = buildRequestPayload(
            systemInstruction = "Return {\"ok\":true}.",
            userPrompt = "ping",
            schema = pingSchema,
            maxOutputTokens = 32,
            thinkingLevel = "MINIMAL"
        )
        val startedMs = System.currentTimeMillis()
        val (_, usedModel, badge) = executePayloadsWithFallbackDetailed(
            primaryPayload = pingPayload,
            fallbackPayload = pingPayload,
            primaryTimeoutMs = 10_000L,
            fallbackTimeoutMs = 10_000L,
            extraGeminiKeys = extraGeminiKeys,
            preferredModelId = preferredModelId
        )
        val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L)
        recordProviderBadge(badge)
        return GeminiSpeedCheckResult(
            modelUsed = usedModel,
            latencyMs = elapsedMs,
            activeKeyCount = keyPool.size,
            providerBadge = badge
        )
    }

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

    /**
     * Compact MCQ schema cuts output tokens ~40% for ultra-fast generation:
     * t = topicTitle, c = extractedConcepts, items = [{ q, o, a, e }].
     */
    private fun buildCompactQuizSchemaJson(): JSONObject = JSONObject().apply {
        val mcqItemSchema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("q", JSONObject().apply {
                    put("type", "STRING")
                    put("description", "Question under 250 chars")
                })
                put("o", JSONObject().apply {
                    put("type", "ARRAY")
                    put("items", JSONObject().apply {
                        put("type", "STRING")
                    })
                    put("description", "4 distinct options each under 90 chars")
                })
                put("a", JSONObject().apply {
                    put("type", "INTEGER")
                    put("description", "Correct option index 0..3")
                })
                put("e", JSONObject().apply {
                    put("type", "STRING")
                    put("description", "Short 1-line explanation under 140 chars")
                })
            })
            put("required", JSONArray(listOf("q", "o", "a", "e")))
        }

        put("type", "OBJECT")
        put("properties", JSONObject().apply {
            put("t", JSONObject().apply {
                put("type", "STRING")
                put("description", "Short topic title")
            })
            put("c", JSONObject().apply {
                put("type", "STRING")
                put("description", "1-line key concept summary")
            })
            put("items", JSONObject().apply {
                put("type", "ARRAY")
                put("items", mcqItemSchema)
            })
        })
        put("required", JSONArray(listOf("t", "items")))
    }

    private fun buildRequestPayload(
        systemInstruction: String,
        userPrompt: String,
        schema: JSONObject,
        maxOutputTokens: Int,
        thinkingLevel: String? = "MINIMAL"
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
            put("temperature", 0.2)
            if (thinkingLevel != null) {
                put("thinkingConfig", JSONObject().apply {
                    put("thinkingLevel", thinkingLevel)
                })
            }
        })
    }

    private suspend fun executeGeminiRequest(
        modelName: String,
        payload: JSONObject,
        apiKeyOverride: String = GeminiConfig.apiKey()
    ): String {
        val request = Request.Builder()
            .url("$GEMINI_BASE_URL/$modelName:generateContent")
            .header("x-goog-api-key", apiKeyOverride)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        return suspendCancellableCoroutine { cont ->
            val call = fastOkHttpClient.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) {
                        cont.resumeWithException(e)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        try {
                            val rawBody = res.body?.string().orEmpty()
                            if (!res.isSuccessful) {
                                val apiError = try {
                                    JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                                } catch (_: Exception) {
                                    ""
                                }
                                val safeMessage = redactAllKeys(apiError, listOf(apiKeyOverride))
                                    .ifBlank { "Gemini API request failed with HTTP ${res.code}." }
                                if (cont.isActive) {
                                    cont.resumeWithException(GeminiHttpException(res.code, safeMessage, rawBody))
                                }
                                return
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
                            if (cont.isActive) {
                                cont.resume(textBuilder.toString())
                            }
                        } catch (e: Exception) {
                            if (cont.isActive) {
                                cont.resumeWithException(e)
                            }
                        }
                    }
                }
            })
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
        thinkingLevel: String? = "MINIMAL"
    ): JSONObject = buildMultiMediaPayload(
        systemInstruction = systemInstruction,
        userPrompt = userPrompt,
        mediaItems = listOf(imageBytes to mimeType),
        schema = schema,
        maxOutputTokens = maxOutputTokens,
        thinkingLevel = thinkingLevel
    )

    private fun buildMultiMediaPayload(
        systemInstruction: String,
        userPrompt: String,
        mediaItems: List<Pair<ByteArray, String>>,
        schema: JSONObject,
        maxOutputTokens: Int,
        thinkingLevel: String? = "MINIMAL"
    ): JSONObject = JSONObject().apply {
        put("systemInstruction", JSONObject().apply {
            put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
        })
        put("contents", JSONArray().put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().apply {
                put(JSONObject().put("text", userPrompt))
                mediaItems.forEach { (bytes, mimeType) ->
                    val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    put(JSONObject().put("inlineData", JSONObject().apply {
                        put("mimeType", mimeType.ifBlank { "image/jpeg" })
                        put("data", base64)
                    }))
                }
            })
        }))
        put("generationConfig", JSONObject().apply {
            put("responseMimeType", "application/json")
            put("responseSchema", schema)
            put("maxOutputTokens", maxOutputTokens)
            put("temperature", 0.2)
            if (thinkingLevel != null) {
                put("thinkingConfig", JSONObject().apply {
                    put("thinkingLevel", thinkingLevel)
                })
            }
        })
    }

    private fun stripThinkingConfig(payload: JSONObject): JSONObject {
        val copy = JSONObject(payload.toString())
        copy.optJSONObject("generationConfig")?.remove("thinkingConfig")
        return copy
    }

    private suspend fun executePayloadsWithFallback(
        primaryPayload: JSONObject,
        fallbackPayload: JSONObject,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        extraGeminiKeys: List<String> = emptyList(),
        preferredModelId: String = PRIMARY_MODEL
    ): String {
        val result = executePayloadsWithFallbackDetailed(
            primaryPayload = primaryPayload,
            fallbackPayload = fallbackPayload,
            primaryTimeoutMs = primaryTimeoutMs,
            fallbackTimeoutMs = fallbackTimeoutMs,
            extraGeminiKeys = extraGeminiKeys,
            preferredModelId = preferredModelId
        )
        recordProviderBadge(result.third)
        return result.first
    }

    private suspend fun executePayloadsWithFallbackDetailed(
        primaryPayload: JSONObject,
        fallbackPayload: JSONObject,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        extraGeminiKeys: List<String> = emptyList(),
        preferredModelId: String = PRIMARY_MODEL
    ): Triple<String, String, String> {
        val keyPool = buildGeminiKeyPool(extraGeminiKeys)
        if (keyPool.isEmpty()) {
            throw IllegalStateException(
                "GEMINI_API_KEY is not configured. Add one or more Gemini keys in Studio Settings."
            )
        }

        val cleanPreferred = preferredModelId.trim().ifBlank { PRIMARY_MODEL }
        val baseChain = buildList {
            add(Triple(cleanPreferred, primaryPayload, primaryTimeoutMs))
            if (cleanPreferred != PRIMARY_MODEL) {
                add(Triple(PRIMARY_MODEL, primaryPayload, primaryTimeoutMs))
            }
            if (cleanPreferred != FALLBACK_MODEL) {
                add(Triple(FALLBACK_MODEL, fallbackPayload, fallbackTimeoutMs))
            }
        }
        val modelChain = baseChain
        val keyIndexMap = keyPool.withIndex().associate { (i, k) -> k to (i + 1) }

        val nowMs = System.currentTimeMillis()
        val healthyAttempts = mutableListOf<Pair<Triple<String, JSONObject, Long>, String>>()
        val cooldownAttempts = mutableListOf<Pair<Triple<String, JSONObject, Long>, String>>()
        for (modelEntry in modelChain) {
            for (key in keyPool) {
                val fp = keyFingerprint(key)
                val keyStatus = keyStatusByFingerprint[fp]
                val isKeyInvalid = keyStatus?.state == GeminiKeyState.INVALID
                val isKeyCooling = keyStatus?.isCoolingDown(nowMs) == true
                if (isKeyInvalid) continue
                val pair = modelEntry to key
                if (isKeyCooling || isSlotCoolingDown(modelEntry.first, key, nowMs)) {
                    cooldownAttempts.add(pair)
                } else {
                    healthyAttempts.add(pair)
                }
            }
        }
        // Always prefer healthy slots first; only retry cooled slots sparingly if none are healthy
        val attemptPlan = if (healthyAttempts.isNotEmpty()) {
            healthyAttempts
        } else {
            cooldownAttempts.take(2)
        }

        if (attemptPlan.isEmpty()) {
            throw IllegalStateException("All configured Gemini keys are marked Invalid or in quota cooldown.")
        }

        var lastError: Exception? = null
        val thinkingUnsupportedModels = mutableSetOf<String>()

        for ((planIdx, slot) in attemptPlan.withIndex()) {
            val (modelEntry, activeKey) = slot
            val (modelName, payload, timeoutMs) = modelEntry
            val keyNum = keyIndexMap[activeKey] ?: 1
            val badge = "Gemini #$keyNum"
            val fp = keyFingerprint(activeKey)
            val skipThinking = modelName in thinkingUnsupportedModels

            try {
                val effectivePayload = if (skipThinking) stripThinkingConfig(payload) else payload
                val text = withTimeout(timeoutMs) {
                    executeGeminiRequest(modelName, effectivePayload, apiKeyOverride = activeKey)
                }
                markSlotHealthy(modelName, activeKey)
                keyStatusByFingerprint[fp] = GeminiKeyStatusInfo(GeminiKeyState.ACTIVE)
                notifyKeyStatusesChanged()
                recordProviderBadge(badge)
                return Triple(text, modelName, badge)
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = e
                markSlotCooldown(modelName, activeKey, COOLDOWN_TIMEOUT_MS)
                Log.w(TAG, "Gemini $badge ($modelName) timed out after ${timeoutMs}ms; switching key/model.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiHttpException) {
                lastError = e
                val lower = e.message.lowercase()
                val isThinkingUnsupported = e.statusCode == 400 &&
                    ("thinking" in lower || "unknown name" in lower || "invalid argument" in lower) &&
                    "no longer available" !in lower
                if (isThinkingUnsupported && modelName !in thinkingUnsupportedModels) {
                    thinkingUnsupportedModels.add(modelName)
                    try {
                        val text = withTimeout(timeoutMs) {
                            executeGeminiRequest(modelName, stripThinkingConfig(payload), apiKeyOverride = activeKey)
                        }
                        markSlotHealthy(modelName, activeKey)
                        keyStatusByFingerprint[fp] = GeminiKeyStatusInfo(GeminiKeyState.ACTIVE)
                        notifyKeyStatusesChanged()
                        recordProviderBadge(badge)
                        return Triple(text, modelName, badge)
                    } catch (retryCancel: CancellationException) {
                        throw retryCancel
                    } catch (retryErr: Exception) {
                        lastError = retryErr
                    }
                }
                val isAuthFailure = e.statusCode in setOf(401, 403)
                val isModelMissing = e.statusCode == 404 || "no longer available" in lower
                val isQuota = e.statusCode == 429 || "resource_exhausted" in lower || "quota" in lower || "limit: 20" in lower
                val loopNow = System.currentTimeMillis()
                when {
                    isAuthFailure -> {
                        markSlotCooldown(modelName, activeKey, COOLDOWN_HARD_ERROR_MS, loopNow)
                        keyStatusByFingerprint[fp] = GeminiKeyStatusInfo(
                            state = GeminiKeyState.INVALID,
                            reason = "Invalid or unauthorized key"
                        )
                        notifyKeyStatusesChanged()
                    }
                    isQuota -> {
                        val cooldownMs = parseRetryCooldownMs(e.rawErrorBody, e.message)
                        markSlotCooldown(modelName, activeKey, cooldownMs, loopNow)
                        keyStatusByFingerprint[fp] = GeminiKeyStatusInfo(
                            state = GeminiKeyState.COOLDOWN,
                            cooldownUntilMs = loopNow + cooldownMs,
                            reason = "Quota / rate limit reached"
                        )
                        notifyKeyStatusesChanged()
                    }
                    isModelMissing -> {
                        markSlotCooldown(modelName, activeKey, COOLDOWN_HARD_ERROR_MS, loopNow)
                    }
                    e.statusCode in setOf(500, 503, 504) -> {
                        markSlotCooldown(modelName, activeKey, COOLDOWN_TIMEOUT_MS, loopNow)
                    }
                }
                val canFailOver = isQuota || isModelMissing || e.statusCode in setOf(500, 503, 504) ||
                    (isAuthFailure && planIdx < attemptPlan.lastIndex)
                if (!canFailOver) {
                    throw IllegalStateException(
                        redactAllKeys(e.message, keyPool).ifBlank { "Gemini API error (HTTP ${e.statusCode})." }
                    )
                }
                Log.w(TAG, "Gemini $badge ($modelName) hit HTTP ${e.statusCode}; rotating immediately.")
            } catch (e: Exception) {
                lastError = e
                if (!isTransientFailure(e)) {
                    throw IllegalStateException(
                        redactAllKeys(e.localizedMessage.orEmpty(), keyPool)
                            .ifBlank { "Failed calling Gemini model $modelName." }
                    )
                }
                markSlotCooldown(modelName, activeKey, COOLDOWN_TIMEOUT_MS)
            }
        }

        val err = lastError
        val safeMsg = when (err) {
            is TimeoutCancellationException -> "Request timed out (15s) across available Gemini keys. Tap Retry Now or switch key."
            is GeminiHttpException -> redactAllKeys(err.message, keyPool)
                .ifBlank { "Gemini quota/rate limit reached (HTTP ${err.statusCode}). Add a backup key or Groq/OpenRouter key in Settings." }
            else -> redactAllKeys(err?.localizedMessage.orEmpty(), keyPool)
                .ifBlank { "All configured Gemini keys failed or are in cooldown. Please try again or use Manual Editor." }
        }
        throw IllegalStateException(safeMsg)
    }

    private suspend fun executeOpenAiCompatJson(
        endpointUrl: String,
        modelName: String,
        apiKey: String,
        systemInstruction: String,
        userPrompt: String,
        maxOutputTokens: Int,
        extraHeaders: Map<String, String> = emptyMap(),
        providerBadge: String
    ): String {
        val body = JSONObject().apply {
            put("model", modelName)
            put("temperature", 0.2)
            put("max_tokens", maxOutputTokens.coerceIn(256, 4096))
            put("response_format", JSONObject().put("type", "json_object"))
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemInstruction)
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }
        val reqBuilder = Request.Builder()
            .url(endpointUrl)
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMediaType))
        extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

        return withTimeout(PRIMARY_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val call = fastOkHttpClient.newCall(reqBuilder.build())
                cont.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) cont.resumeWithException(e)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        response.use { res ->
                            try {
                                val raw = res.body?.string().orEmpty()
                                if (!res.isSuccessful) {
                                    val msg = try {
                                        JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                                    } catch (_: Exception) {
                                        ""
                                    }
                                    val safe = redactAllKeys(msg, listOf(apiKey))
                                        .ifBlank { "$providerBadge returned HTTP ${res.code}" }
                                    if (cont.isActive) cont.resumeWithException(IOException(safe))
                                    return
                                }
                                val json = JSONObject(raw)
                                val content = json.optJSONArray("choices")
                                    ?.optJSONObject(0)
                                    ?.optJSONObject("message")
                                    ?.optString("content")
                                    .orEmpty()
                                if (content.isBlank()) {
                                    throw IllegalStateException("$providerBadge returned empty content.")
                                }
                                if (cont.isActive) cont.resume(content)
                            } catch (e: Exception) {
                                if (cont.isActive) cont.resumeWithException(e)
                            }
                        }
                    }
                })
            }
        }
    }

    private suspend fun generateJsonWithFallback(
        systemInstruction: String,
        userPrompt: String,
        schema: JSONObject,
        maxOutputTokens: Int,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        extraGeminiKeys: List<String> = emptyList(),
        preferredModelId: String = PRIMARY_MODEL,
        groqApiKey: String = "",
        openRouterApiKey: String = ""
    ): String {
        val primaryPayload = buildRequestPayload(
            systemInstruction = systemInstruction,
            userPrompt = userPrompt,
            schema = schema,
            maxOutputTokens = maxOutputTokens,
            thinkingLevel = "MINIMAL"
        )
        val fallbackPayload = buildRequestPayload(
            systemInstruction = systemInstruction,
            userPrompt = userPrompt,
            schema = schema,
            maxOutputTokens = maxOutputTokens,
            thinkingLevel = "LOW"
        )
        var geminiFailure: Exception? = null
        try {
            return executePayloadsWithFallback(
                primaryPayload = primaryPayload,
                fallbackPayload = fallbackPayload,
                primaryTimeoutMs = primaryTimeoutMs,
                fallbackTimeoutMs = fallbackTimeoutMs,
                extraGeminiKeys = extraGeminiKeys,
                preferredModelId = preferredModelId
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            geminiFailure = e
        }

        // Secondary free text fallback #1: Groq Free
        val cleanGroq = groqApiKey.trim()
        if (cleanGroq.isNotBlank()) {
            try {
                val res = executeOpenAiCompatJson(
                    endpointUrl = GROQ_CHAT_URL,
                    modelName = GROQ_FREE_MODEL,
                    apiKey = cleanGroq,
                    systemInstruction = "$systemInstruction Return strict valid JSON only matching schema.",
                    userPrompt = userPrompt,
                    maxOutputTokens = maxOutputTokens,
                    providerBadge = "Groq Free"
                )
                recordProviderBadge("Groq Free")
                return res
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Groq fallback failed: ${e.javaClass.simpleName}")
            }
        }

        // Secondary free text fallback #2: OpenRouter Free
        val cleanOpenRouter = openRouterApiKey.trim()
        if (cleanOpenRouter.isNotBlank()) {
            val orHeaders = mapOf(
                "HTTP-Referer" to "https://futurevision.aimanager.app",
                "X-Title" to "Future Vision AI Manager"
            )
            for (model in listOf(OPENROUTER_FREE_MODEL, OPENROUTER_FALLBACK_FREE_MODEL)) {
                try {
                    val res = executeOpenAiCompatJson(
                        endpointUrl = OPENROUTER_CHAT_URL,
                        modelName = model,
                        apiKey = cleanOpenRouter,
                        systemInstruction = "$systemInstruction Return strict valid JSON only matching schema.",
                        userPrompt = userPrompt,
                        maxOutputTokens = maxOutputTokens,
                        extraHeaders = orHeaders,
                        providerBadge = "OpenRouter Free"
                    )
                    recordProviderBadge("OpenRouter Free")
                    return res
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "OpenRouter fallback ($model) failed: ${e.javaClass.simpleName}")
                }
            }
        }

        throw geminiFailure ?: IllegalStateException("All AI providers failed. Use Manual MCQ Editor or add a backup key.")
    }

    suspend fun generateNotice(
        topic: String,
        category: NoticeCategory,
        audience: String,
        extraGeminiKeys: List<String> = emptyList(),
        preferredModelId: String = PRIMARY_MODEL,
        groqApiKey: String = "",
        openRouterApiKey: String = ""
    ): NoticeDraft {
        val instruction = "Academic Telegram notice writer. Return concise JSON only with keys title,category,audience,body,actionNote. Under 1500 chars."

        val prompt = buildString {
            append("Cat:${category.label}")
            if (audience.isNotBlank()) append(" | Audience:${audience.trim()}")
            append("\n").append(topic.trim())
        }

        val jsonString = generateJsonWithFallback(
            systemInstruction = instruction,
            userPrompt = prompt,
            schema = buildNoticeSchemaJson(),
            maxOutputTokens = 1024,
            extraGeminiKeys = extraGeminiKeys,
            preferredModelId = preferredModelId,
            groqApiKey = groqApiKey,
            openRouterApiKey = openRouterApiKey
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
        questionCount: Int,
        extraGeminiKeys: List<String> = emptyList(),
        preferredModelId: String = PRIMARY_MODEL,
        groqApiKey: String = "",
        openRouterApiKey: String = ""
    ): QuizDraft {
        val clampedCount = clampQuizCount(questionCount)
        val instruction = "Fast Telegram MCQ generator. Return compact JSON {t,c,items:[{q,o,a,e}]}. " +
            "q<250 chars, 4 distinct o<90 chars, a=0..3, e=1-line<140 chars."

        val prompt = "Count:$clampedCount | Level:${difficulty.label} | Topic:${topic.trim()}"

        val tokenBudget = (clampedCount * 220 + 300).coerceIn(1024, 6144)
        val jsonString = generateJsonWithFallback(
            systemInstruction = instruction,
            userPrompt = prompt,
            schema = buildCompactQuizSchemaJson(),
            maxOutputTokens = tokenBudget,
            primaryTimeoutMs = PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = FALLBACK_TIMEOUT_MS,
            extraGeminiKeys = extraGeminiKeys,
            preferredModelId = preferredModelId,
            groqApiKey = groqApiKey,
            openRouterApiKey = openRouterApiKey
        )

        return parseQuizDraftJson(
            jsonString = jsonString,
            fallbackTitle = topic.trim().take(60)
        )
    }

    /**
     * Multimodal Image-to-MCQ pipeline for one or more images in a single compact batch payload.
     */
    suspend fun generateQuizFromImage(
        sourceImage: QuizSourceImage,
        optionalFocusPrompt: String,
        difficulty: QuizDifficulty,
        questionCount: Int,
        extraGeminiKeys: List<String> = emptyList()
    ): QuizDraft = generateQuizFromImageBatch(
        batchImages = listOf(sourceImage),
        optionalFocusPrompt = optionalFocusPrompt,
        difficulty = difficulty,
        questionCount = questionCount,
        extraGeminiKeys = extraGeminiKeys
    )

    suspend fun generateQuizFromImageBatch(
        batchImages: List<QuizSourceImage>,
        optionalFocusPrompt: String,
        difficulty: QuizDifficulty,
        questionCount: Int,
        extraGeminiKeys: List<String> = emptyList(),
        preferredModelId: String = PRIMARY_MODEL
    ): QuizDraft {
        val validImages = batchImages.filter { it.imageBytes.isNotEmpty() }
        if (validImages.isEmpty()) {
            throw IllegalArgumentException("No valid image bytes in this batch.")
        }
        val clampedCount = clampQuizCount(questionCount)
        val instruction = "Fast OCR-to-MCQ extractor for ${validImages.size} notes page(s). " +
            "Return compact JSON {t,c,items:[{q,o,a,e}]}. " +
            "q<250 chars, 4 distinct o<90 chars, a=0..3, e=1-line<140 chars."

        val prompt = buildString {
            append("Extract $clampedCount distinct MCQs | Level:${difficulty.label}")
            if (optionalFocusPrompt.isNotBlank()) {
                append(" | Focus:${optionalFocusPrompt.trim()}")
            }
        }

        val tokenBudget = (clampedCount * 220 + 350).coerceIn(1024, 5120)
        val schema = buildCompactQuizSchemaJson()
        val mediaPairs = validImages.map { it.imageBytes to it.mimeType }
        val primaryPayload = buildMultiMediaPayload(
            systemInstruction = instruction,
            userPrompt = prompt,
            mediaItems = mediaPairs,
            schema = schema,
            maxOutputTokens = tokenBudget,
            thinkingLevel = "MINIMAL"
        )
        val fallbackPayload = buildMultiMediaPayload(
            systemInstruction = instruction,
            userPrompt = prompt,
            mediaItems = mediaPairs,
            schema = schema,
            maxOutputTokens = tokenBudget,
            thinkingLevel = "LOW"
        )

        val jsonString = executePayloadsWithFallback(
            primaryPayload = primaryPayload,
            fallbackPayload = fallbackPayload,
            primaryTimeoutMs = PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = FALLBACK_TIMEOUT_MS,
            extraGeminiKeys = extraGeminiKeys,
            preferredModelId = preferredModelId
        )
        Log.i(TAG, "Image batch (${validImages.size} photo(s)) extracted to MCQ draft in memory.")
        return parseQuizDraftJson(
            jsonString = jsonString,
            fallbackTitle = optionalFocusPrompt.trim().take(60).ifBlank { "Notes Quiz" }
        )
    }

    /**
     * Unlimited-photo Notes-to-MCQ pipeline:
     * - Quota Saver ON (default): packs up to 6 compressed photos/request with concurrency = 1 (sequential),
     *   protecting free-tier daily limits (limit: 20).
     * - Turbo Mode (quotaSaverMode = false): 3 photos/batch with concurrency = 3 (parallel fast).
     */
    suspend fun generateQuizFromImagesBatched(
        allImages: List<QuizSourceImage>,
        optionalFocusPrompt: String,
        difficulty: QuizDifficulty,
        totalQuestionCount: Int,
        extraGeminiKeys: List<String> = emptyList(),
        preferredModelId: String = PRIMARY_MODEL,
        quotaSaverMode: Boolean = true,
        batchSize: Int = if (quotaSaverMode) QUOTA_SAVER_BATCH_SIZE else NOTES_BATCH_SIZE,
        maxConcurrency: Int = if (quotaSaverMode) QUOTA_SAVER_CONCURRENCY else NOTES_MAX_CONCURRENCY,
        onProgress: (NotesBatchProgress) -> Unit = {},
        onPartialResult: suspend (QuizDraft, NotesBatchProgress) -> Unit = { _, _ -> }
    ): BatchedQuizGenerationResult = coroutineScope {
        if (allImages.isEmpty()) {
            throw IllegalArgumentException("Upload at least one notes photo first.")
        }
        val safeBatchSize = batchSize.coerceIn(1, 8)
        val targetTotal = clampQuizCount(totalQuestionCount)
        val chunks = allImages.chunked(safeBatchSize)
        val totalBatches = chunks.size

        // Allocate questions smartly across batches so every batch contributes useful MCQs
        val perBatchTarget = chunks.indices.map { idx ->
            val base = (targetTotal / totalBatches).coerceAtLeast(1)
            val remainder = if (totalBatches <= targetTotal) targetTotal % totalBatches else 0
            (base + if (idx < remainder) 1 else 0).coerceIn(1, MAX_QUIZ_QUESTIONS)
        }

        val completedCounter = AtomicInteger(0)
        val failedCounter = AtomicInteger(0)
        val semaphore = Semaphore(maxConcurrency.coerceIn(1, 4))
        val mergeMutex = Mutex()
        val successByIndex = mutableMapOf<Int, QuizDraft>()
        val fallbackTitle = optionalFocusPrompt.trim().take(60).ifBlank { "Notes Quiz" }
        val maxFinal = if (totalBatches <= targetTotal) targetTotal else MAX_QUIZ_QUESTIONS

        onProgress(
            NotesBatchProgress(
                completedBatches = 0,
                totalBatches = totalBatches,
                currentBatchLabel = "Running $totalBatches parallel batch(es)…",
                failedCount = 0,
                questionsReadyCount = 0,
                isStreaming = false
            )
        )

        val batchOutcomes = chunks.mapIndexed { idx, batchPhotos ->
            async {
                semaphore.withPermit {
                    currentCoroutineContext().ensureActive()
                    try {
                        val draft = generateQuizFromImageBatch(
                            batchImages = batchPhotos,
                            optionalFocusPrompt = optionalFocusPrompt,
                            difficulty = difficulty,
                            questionCount = perBatchTarget[idx],
                            extraGeminiKeys = extraGeminiKeys,
                            preferredModelId = preferredModelId
                        )
                        val done = completedCounter.incrementAndGet()
                        val (partialMerged, progressSnapshot) = mergeMutex.withLock {
                            successByIndex[idx] = draft
                            val sorted = successByIndex.entries.sortedBy { it.key }.map { it.value }
                            val mergedNow = McqJsonParser.mergeAndDeduplicate(
                                drafts = sorted,
                                fallbackTitle = fallbackTitle,
                                numberWise = true,
                                maxTotal = maxFinal
                            )
                            val prog = NotesBatchProgress(
                                completedBatches = done,
                                totalBatches = totalBatches,
                                currentBatchLabel = "Completed $done/$totalBatches batches • ${mergedNow.items.size} questions ready",
                                failedCount = failedCounter.get(),
                                questionsReadyCount = mergedNow.items.size,
                                isStreaming = done < totalBatches
                            )
                            mergedNow to prog
                        }
                        onProgress(progressSnapshot)
                        if (partialMerged.items.isNotEmpty()) {
                            onPartialResult(partialMerged, progressSnapshot)
                        }
                        Triple(idx, draft, null as NotesBatchRecord?)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val fails = failedCounter.incrementAndGet()
                        val done = completedCounter.incrementAndGet()
                        val safeErr = GeminiConfig.redactSensitive(e.localizedMessage)
                            .ifBlank { "OCR batch failed. Tap Retry to reprocess." }
                        val readyCount = mergeMutex.withLock {
                            successByIndex.values.sumOf { it.items.size }
                        }
                        onProgress(
                            NotesBatchProgress(
                                completedBatches = done,
                                totalBatches = totalBatches,
                                currentBatchLabel = "Batch ${idx + 1} failed • $readyCount ready",
                                failedCount = fails,
                                questionsReadyCount = readyCount,
                                isStreaming = done < totalBatches
                            )
                        )
                        Triple(
                            idx,
                            null as QuizDraft?,
                            NotesBatchRecord(
                                batchIndex = idx,
                                images = batchPhotos,
                                status = NotesBatchStatus.FAILED,
                                extractedCount = 0,
                                errorMessage = safeErr
                            )
                        )
                    }
                }
            }
        }.awaitAll()

        val sortedSuccesses = batchOutcomes
            .sortedBy { it.first }
            .mapNotNull { it.second }
        val failedBatches = batchOutcomes
            .sortedBy { it.first }
            .mapNotNull { it.third }

        if (sortedSuccesses.isEmpty()) {
            val firstError = failedBatches.firstOrNull()?.errorMessage
                ?: "All photo batches failed OCR. Please check your Gemini API key and retry."
            throw IllegalStateException(firstError)
        }

        val merged = McqJsonParser.mergeAndDeduplicate(
            drafts = sortedSuccesses,
            fallbackTitle = fallbackTitle,
            numberWise = true,
            maxTotal = maxFinal
        )

        if (merged.items.isEmpty()) {
            throw IllegalStateException("No valid MCQ questions could be extracted from the uploaded photos.")
        }

        BatchedQuizGenerationResult(
            draft = merged,
            succeededBatchCount = sortedSuccesses.size,
            failedBatches = failedBatches
        )
    }

    private fun parseQuizDraftJson(
        jsonString: String,
        fallbackTitle: String
    ): QuizDraft {
        val draft = McqJsonParser.parseQuizDraft(
            rawResponse = jsonString,
            fallbackTitle = fallbackTitle
        )
        // Security policy: never log quiz questions, answers, or OCR text.
        Log.i(TAG, "Ephemeral MCQ quiz draft parsed in memory (${draft.items.size} items).")
        return draft
    }

    /**
     * Parses a Hindi/Hinglish or English voice/text command from the Female AI Voice Avatar
     * into a structured app action, quantity/numbering preference, and IST schedule timestamp.
     */
    suspend fun parseAssistantIntent(
        userCommand: String,
        attachedNote: AttachedAssistantNote?,
        hasSelectedGalleryMedia: Boolean,
        extraGeminiKeys: List<String> = emptyList(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): AssistantParsedIntent {
        val cleanCmd = userCommand.trim()
        if (cleanCmd.isBlank()) {
            throw IllegalArgumentException("Please speak or type a command first.")
        }

        val istFormatter = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm (EEE)", java.util.Locale.US).apply {
            timeZone = AssistantDefaults.IST_TIME_ZONE
        }
        val currentIstLabel = istFormatter.format(java.util.Date(nowEpochMs))

        val systemInstruction = "Intent parser for Future Vision's polite female Hinglish AI assistant (user: Piyush sir). " +
            "Return strict JSON. Actions: generate_mcq_quiz, draft_notice, generate_poster, send_gallery, general_chat. " +
            "numberWise=true if user wants numbered MCQs. Default questionCount=5 (1..20). " +
            "For times like 'shaam 6 baje' (18:00), 'subah 9 baje' (09:00), 'kal 8 baje' (dayOffset=1,hour24=8), set shouldSchedule=true + IST fields. " +
            "Keep spokenReply short, warm, Hinglish."

        val schema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("action", JSONObject().apply {
                    put("type", "STRING")
                    put("enum", JSONArray(AssistantActionType.entries.map { it.wireValue }))
                })
                put("topic", JSONObject().apply {
                    put("type", "STRING")
                })
                put("questionCount", JSONObject().apply {
                    put("type", "INTEGER")
                })
                put("numberWise", JSONObject().apply {
                    put("type", "BOOLEAN")
                })
                put("shouldSchedule", JSONObject().apply {
                    put("type", "BOOLEAN")
                })
                put("scheduledTimeIsoIst", JSONObject().apply {
                    put("type", "STRING")
                })
                put("scheduledHour24", JSONObject().apply {
                    put("type", "INTEGER")
                })
                put("scheduledMinute", JSONObject().apply {
                    put("type", "INTEGER")
                })
                put("dayOffset", JSONObject().apply {
                    put("type", "INTEGER")
                })
                put("spokenReply", JSONObject().apply {
                    put("type", "STRING")
                })
            })
            put("required", JSONArray(listOf("action", "spokenReply")))
        }

        val userPrompt = buildString {
            append("IST:").append(currentIstLabel)
            append(" | Note:").append(attachedNote?.let { "${it.kind.label}:${it.displayName}" } ?: "None")
            append(" | Gallery:").append(if (hasSelectedGalleryMedia) "Yes" else "No")
            append("\nCmd:").append(cleanCmd)
        }

        val jsonString = generateJsonWithFallback(
            systemInstruction = systemInstruction,
            userPrompt = userPrompt,
            schema = schema,
            maxOutputTokens = 512,
            extraGeminiKeys = extraGeminiKeys
        )
        val json = JSONObject(jsonString)
        val action = AssistantActionType.fromWire(json.optString("action", "general_chat"))
        val rawHour = if (json.has("scheduledHour24") && !json.isNull("scheduledHour24")) {
            json.optInt("scheduledHour24").takeIf { it in 0..23 }
        } else null
        val rawMinute = if (json.has("scheduledMinute") && !json.isNull("scheduledMinute")) {
            json.optInt("scheduledMinute").coerceIn(0, 59)
        } else null
        val iso = json.optString("scheduledTimeIsoIst", "").trim().takeIf { it.isNotBlank() }

        return AssistantParsedIntent(
            action = action,
            topic = json.optString("topic", "").trim(),
            questionCount = clampQuizCount(json.optInt("questionCount", 5)),
            numberWise = json.optBoolean("numberWise", true),
            shouldSchedule = json.optBoolean("shouldSchedule", false),
            scheduledTimeIsoIst = iso,
            scheduledHour24 = rawHour,
            scheduledMinute = rawMinute,
            dayOffset = json.optInt("dayOffset", 0).coerceIn(0, 30),
            spokenReply = json.optString("spokenReply", "").trim()
        )
    }

    /**
     * Generates MCQ quiz questions from an attached Image, PDF, or Text note,
     * with optional number-wise (`1.`, `2.`, `3.`) question formatting for Telegram polls.
     */
    suspend fun generateQuizFromNotes(
        note: AttachedAssistantNote,
        focusPrompt: String,
        questionCount: Int,
        numberWise: Boolean,
        difficulty: QuizDifficulty = QuizDifficulty.INTERMEDIATE
    ): QuizDraft {
        val clampedCount = clampQuizCount(questionCount)
        val rawDraft = when (note.kind) {
            AttachedNoteKind.IMAGE -> {
                val bytes = note.bytes
                    ?: throw IllegalArgumentException("Attached image bytes are empty.")
                generateQuizFromImage(
                    sourceImage = QuizSourceImage(
                        imageBytes = bytes,
                        mimeType = note.mimeType,
                        displayName = note.displayName
                    ),
                    optionalFocusPrompt = focusPrompt,
                    difficulty = difficulty,
                    questionCount = clampedCount
                )
            }

            AttachedNoteKind.PDF -> {
                val pdfBytes = note.bytes
                    ?: throw IllegalArgumentException("Attached PDF bytes are empty.")
                val instruction = "Fast PDF-to-MCQ extractor. Return compact JSON {t,c,items:[{q,o,a,e}]}. " +
                    "q<250 chars, 4 distinct o<90 chars, a=0..3, e=1-line<140 chars."
                val prompt = buildString {
                    append("Extract $clampedCount distinct MCQs | Level:${difficulty.label}")
                    if (focusPrompt.isNotBlank()) append(" | Focus:${focusPrompt.trim()}")
                }
                val tokenBudget = (clampedCount * 220 + 350).coerceIn(1024, 5120)
                val schema = buildCompactQuizSchemaJson()
                val jsonString = executePayloadsWithFallback(
                    primaryPayload = buildMultimodalPayload(
                        systemInstruction = instruction,
                        userPrompt = prompt,
                        imageBytes = pdfBytes,
                        mimeType = "application/pdf",
                        schema = schema,
                        maxOutputTokens = tokenBudget,
                        thinkingLevel = "MINIMAL"
                    ),
                    fallbackPayload = buildMultimodalPayload(
                        systemInstruction = instruction,
                        userPrompt = prompt,
                        imageBytes = pdfBytes,
                        mimeType = "application/pdf",
                        schema = schema,
                        maxOutputTokens = tokenBudget,
                        thinkingLevel = "LOW"
                    ),
                    primaryTimeoutMs = PRIMARY_TIMEOUT_MS,
                    fallbackTimeoutMs = FALLBACK_TIMEOUT_MS
                )
                parseQuizDraftJson(
                    jsonString = jsonString,
                    fallbackTitle = note.displayName.substringBeforeLast('.').take(50).ifBlank { "PDF Quiz" }
                )
            }

            AttachedNoteKind.TEXT -> {
                val combinedTopic = buildString {
                    if (focusPrompt.isNotBlank()) {
                        append("Focus: ").append(focusPrompt.trim()).append("\n\n")
                    }
                    append("Source Notes Content:\n")
                    append(note.textContent.take(18_000))
                }
                generateQuiz(
                    topic = combinedTopic,
                    difficulty = difficulty,
                    questionCount = clampedCount
                )
            }
        }
        return if (numberWise) {
            rawDraft.copy(items = AssistantDefaults.formatMcqItemsNumberWise(rawDraft.items))
        } else {
            rawDraft
        }
    }

    /**
     * Rewrites short Hinglish or English poster ideas into a crisp, detailed professional
     * poster prompt (layout, visual hierarchy, color theme, clean typography zones, lighting, aspect ratio).
     */
    suspend fun enhancePosterPrompt(
        rawIdea: String,
        noticeTitleHint: String = "",
        categoryHint: String = "",
        extraGeminiKeys: List<String> = emptyList()
    ): String {
        val cleanIdea = rawIdea.trim()
        if (cleanIdea.isBlank()) {
            throw IllegalArgumentException("Enter a short idea in the AI Poster Prompt box first.")
        }

        val systemInstruction = "Expert Indian coaching/exam poster art director (English/Hinglish input). " +
            "Rewrite into ONE crisp 60-110 word English 3:4 portrait poster prompt keeping exact topic/brand intact: " +
            "safe margins, clear headline/date/CTA zones, royal blue/cyan/gold theme unless asked otherwise, clean lighting, no gibberish/watermarks. JSON only."

        val schema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("enhancedPrompt", JSONObject().apply {
                    put("type", "STRING")
                })
            })
            put("required", JSONArray(listOf("enhancedPrompt")))
        }

        val userPrompt = buildString {
            append("Idea:").append(cleanIdea)
            if (categoryHint.isNotBlank()) append(" | Cat:").append(categoryHint.trim())
            if (noticeTitleHint.isNotBlank()) append(" | Title:").append(noticeTitleHint.trim())
        }

        val jsonString = generateJsonWithFallback(
            systemInstruction = systemInstruction,
            userPrompt = userPrompt,
            schema = schema,
            maxOutputTokens = 384,
            extraGeminiKeys = extraGeminiKeys
        )
        val enhanced = JSONObject(jsonString).optString("enhancedPrompt").trim()
        if (enhanced.isBlank()) {
            throw IllegalStateException("Prompt enhancer returned an empty response. Please try again.")
        }
        Log.i(TAG, "AI poster prompt enhanced in memory.")
        return enhanced
    }

    /**
     * Generates a visual notice poster strictly in RAM with automatic multi-provider fallback:
     * 1. Rotates across all available Gemini API keys (primary BuildConfig key + optional key pool)
     * 2. On quota/429/limit:0/404 exhaustion, falls back to Hugging Face Inference (if BYOK token configured)
     * 3. Falls back to Pollinations Free (if enabled) so users can consistently generate 20+ images/day.
     */
    suspend fun generatePoster(
        prompt: String,
        selectedModel: PosterImageModel = PosterImageModel.GEMINI_3_1_FLASH_IMAGE,
        noticeTitleHint: String = "",
        categoryHint: String = "",
        extraGeminiKeys: List<String> = emptyList(),
        enablePollinationsFallback: Boolean = true,
        huggingFaceToken: String = ""
    ): GeneratedPoster {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) {
            throw IllegalArgumentException("Please enter an AI Poster Prompt first.")
        }

        val keyPool = buildGeminiKeyPool(extraGeminiKeys)
        val cleanHfToken = huggingFaceToken.trim()
        if (keyPool.isEmpty() && cleanHfToken.isBlank() && !enablePollinationsFallback) {
            throw PosterGenerationException(
                PosterErrorInfo(
                    modelName = selectedModel.modelId,
                    reason = "No image provider available. Configure GEMINI_API_KEY or enable a free fallback provider in Settings.",
                    isQuotaOrRateLimit = false
                )
            )
        }

        val enrichedPrompt = buildString {
            append("Design a polished, high-contrast, modern educational announcement poster suitable for sharing in a student Telegram group. ")
            append("Use a clean vertical 3:4 portrait layout, balanced whitespace, refined royal blue, cyan, and gold accents unless the prompt specifies another palette, and sharp readable typography. ")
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

        val modelId = selectedModel.modelId
        val fallbackSuggestion = selectedModel.fallbackCandidates().firstOrNull()
        var lastGeminiError: PosterErrorInfo? = null
        val sensitiveKeysToRedact = buildList {
            addAll(keyPool)
            if (cleanHfToken.isNotBlank()) add(cleanHfToken)
        }

        // 1. Prioritize healthy primary Gemini API key first, skipping keys on cooldown
        if (keyPool.isNotEmpty()) {
            val nowMs = System.currentTimeMillis()
            val orderedKeys = orderKeysByHealth(modelId, keyPool, nowMs)
            for ((offset, activeKey) in orderedKeys.withIndex()) {
                try {
                    val poster = withTimeout(IMAGE_TIMEOUT_MS) {
                        executeImageGenerationRequest(
                            modelName = modelId,
                            payload = payload,
                            originalPrompt = cleanPrompt,
                            apiKeyOverride = activeKey
                        )
                    }
                    slotCooldownUntilMs.remove(slotKey(modelId, activeKey))
                    Log.i(TAG, "Ephemeral notice poster generated in memory via $modelId (key slot #${offset + 1}).")
                    return poster.copy(providerLabel = "Gemini")
                } catch (e: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    markSlotCooldown(modelId, activeKey, COOLDOWN_TIMEOUT_MS)
                    lastGeminiError = PosterErrorInfo(
                        modelName = modelId,
                        reason = "Image generation timed out. Switching to fallback provider if available.",
                        isQuotaOrRateLimit = false,
                        retryAfterSeconds = 5,
                        retryUntilEpochMs = System.currentTimeMillis() + 5_000L,
                        suggestedFallbackModel = fallbackSuggestion
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: GeminiHttpException) {
                    val info = parsePosterErrorInfo(
                        modelId = modelId,
                        httpStatus = e.statusCode,
                        rawBody = e.rawErrorBody,
                        fallbackMessage = redactAllKeys(e.message, sensitiveKeysToRedact),
                        suggestedFallback = fallbackSuggestion
                    )
                    lastGeminiError = info
                    val isHard = e.statusCode in setOf(401, 403, 404)
                    val shouldRotateOrFallback = info.isQuotaOrRateLimit || e.statusCode in setOf(404, 429, 503, 504)
                    if (isHard) {
                        markSlotCooldown(modelId, activeKey, COOLDOWN_HARD_ERROR_MS)
                    } else if (info.isQuotaOrRateLimit || e.statusCode == 429) {
                        markSlotCooldown(modelId, activeKey, COOLDOWN_QUOTA_MS)
                    } else if (e.statusCode in setOf(503, 504)) {
                        markSlotCooldown(modelId, activeKey, COOLDOWN_TIMEOUT_MS)
                    }
                    if (!shouldRotateOrFallback) {
                        break
                    }
                    Log.w(TAG, "Gemini key slot #${offset + 1} hit quota/error (${e.statusCode}); rotating or falling back.")
                } catch (e: Exception) {
                    lastGeminiError = PosterErrorInfo(
                        modelName = modelId,
                        reason = redactAllKeys(e.localizedMessage.orEmpty(), sensitiveKeysToRedact)
                            .ifBlank { "Unable to generate poster image on Gemini." },
                        isQuotaOrRateLimit = false,
                        suggestedFallbackModel = fallbackSuggestion
                    )
                }
            }
        }

        // 2. Optional secondary BYOK provider: Hugging Face Inference API
        if (cleanHfToken.isNotBlank()) {
            try {
                val hfPoster = withTimeout(IMAGE_TIMEOUT_MS) {
                    executeHuggingFaceImageRequest(
                        token = cleanHfToken,
                        enrichedPrompt = enrichedPrompt,
                        originalPrompt = cleanPrompt
                    )
                }
                Log.i(TAG, "Poster generated via Hugging Face fallback provider.")
                return hfPoster
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Hugging Face fallback failed: ${e.javaClass.simpleName}")
            }
        }

        // 3. Free keyless fallback provider: Pollinations AI
        if (enablePollinationsFallback) {
            try {
                val freePoster = withTimeout(IMAGE_TIMEOUT_MS) {
                    executePollinationsImageRequest(
                        enrichedPrompt = enrichedPrompt,
                        originalPrompt = cleanPrompt
                    )
                }
                Log.i(TAG, "Poster generated via Pollinations Free fallback provider.")
                return freePoster
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Pollinations free fallback failed: ${e.javaClass.simpleName}")
            }
        }

        throw PosterGenerationException(
            lastGeminiError ?: PosterErrorInfo(
                modelName = modelId,
                reason = "All configured image providers failed. Wait briefly or add another key/provider in Settings.",
                isQuotaOrRateLimit = true,
                suggestedFallbackModel = fallbackSuggestion
            )
        )
    }

    private fun buildGeminiKeyPool(extraKeys: List<String>): List<String> =
        mergeUniqueKeyPool(
            primaryKey = if (GeminiConfig.isConfigured()) GeminiConfig.apiKey() else null,
            extraKeys = extraKeys
        )

    private fun redactAllKeys(raw: String, keys: List<String>): String {
        var sanitized = GeminiConfig.redactSensitive(raw)
        keys.forEach { key ->
            if (key.isNotBlank()) {
                sanitized = sanitized.replace(key, "[REDACTED_KEY]")
            }
        }
        return sanitized
    }

    private suspend fun executeHuggingFaceImageRequest(
        token: String,
        enrichedPrompt: String,
        originalPrompt: String
    ): GeneratedPoster = withContext(Dispatchers.IO) {
        val hfModel = "black-forest-labs/FLUX.1-schnell"
        val bodyJson = JSONObject().put("inputs", enrichedPrompt).toString()
        val request = Request.Builder()
            .url("https://router.huggingface.co/hf-inference/models/$hfModel")
            .header("Authorization", "Bearer $token")
            .header("Accept", "image/jpeg")
            .header("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Hugging Face fallback returned HTTP ${response.code}.")
            }
            val bytes = response.body?.bytes() ?: ByteArray(0)
            if (bytes.size < 256) {
                throw IOException("Hugging Face returned an empty image.")
            }
            val mime = response.header("Content-Type")
                ?.substringBefore(';')
                ?.takeIf { it.startsWith("image/") }
                ?: "image/jpeg"
            GeneratedPoster(
                imageBytes = bytes,
                mimeType = mime,
                prompt = originalPrompt,
                modelUsed = hfModel,
                providerLabel = "Fallback HF"
            )
        }
    }

    private suspend fun executePollinationsImageRequest(
        enrichedPrompt: String,
        originalPrompt: String
    ): GeneratedPoster = withContext(Dispatchers.IO) {
        val encoded = java.net.URLEncoder.encode(enrichedPrompt.take(480), "UTF-8")
        val seed = (System.currentTimeMillis() % 999_999L).toInt()
        val url = "https://image.pollinations.ai/prompt/$encoded?width=768&height=1024&nologo=true&seed=$seed"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "image/jpeg,image/png")
            .get()
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Pollinations free fallback returned HTTP ${response.code}.")
            }
            val bytes = response.body?.bytes() ?: ByteArray(0)
            if (bytes.size < 256) {
                throw IOException("Pollinations returned an empty image.")
            }
            val mime = response.header("Content-Type")
                ?.substringBefore(';')
                ?.takeIf { it.startsWith("image/") }
                ?: "image/jpeg"
            GeneratedPoster(
                imageBytes = bytes,
                mimeType = mime,
                prompt = originalPrompt,
                modelUsed = "pollinations-flux-free",
                providerLabel = "Fallback Free"
            )
        }
    }

    private suspend fun executeImageGenerationRequest(
        modelName: String,
        payload: JSONObject,
        originalPrompt: String,
        apiKeyOverride: String = GeminiConfig.apiKey()
    ): GeneratedPoster = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$GEMINI_BASE_URL/$modelName:generateContent")
            .header("x-goog-api-key", apiKeyOverride)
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
                val safeMessage = redactAllKeys(apiError, listOf(apiKeyOverride))
                    .ifBlank { "AI poster generation failed with HTTP ${response.code}." }
                throw GeminiHttpException(response.code, safeMessage, rawBody)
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
                                prompt = originalPrompt,
                                modelUsed = modelName,
                                providerLabel = "Gemini"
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

    companion object {
        const val PRIMARY_MODEL_ID = PRIMARY_MODEL
        const val FALLBACK_MODEL_ID = FALLBACK_MODEL
        const val MAX_QUIZ_QUESTIONS = 20
        const val NOTES_BATCH_SIZE = 3
        const val NOTES_MAX_CONCURRENCY = 3
        const val QUOTA_SAVER_BATCH_SIZE = 6
        const val QUOTA_SAVER_CONCURRENCY = 1

        val AVAILABLE_GEMINI_MODELS = listOf(
            GeminiModelOption(
                modelId = "gemini-3.5-flash-lite",
                label = "Gemini 3.5 Flash-Lite",
                subtitle = "Fast default (new & existing keys)"
            ),
            GeminiModelOption(
                modelId = "gemini-4-hydrogen",
                label = "Gemini 4 Hydrogen",
                subtitle = "Smart fallback"
            ),
            GeminiModelOption(
                modelId = "gemini-2.5-flash",
                label = "Gemini 2.5 Flash",
                subtitle = "Legacy fast (older keys)"
            ),
            GeminiModelOption(
                modelId = "gemini-2.5-flash-lite",
                label = "Gemini 2.5 Flash-Lite",
                subtitle = "Legacy lite (older keys)"
            )
        )

        private const val COOLDOWN_TIMEOUT_MS = 45_000L
        private const val COOLDOWN_QUOTA_MS = 60_000L
        private const val COOLDOWN_DAILY_QUOTA_MS = 15L * 60_000L
        private const val COOLDOWN_HARD_ERROR_MS = 5L * 60_000L

        internal val slotCooldownUntilMs = ConcurrentHashMap<String, Long>()
        internal val keyStatusByFingerprint = ConcurrentHashMap<String, GeminiKeyStatusInfo>()
        internal val preferredFastModel = AtomicReference<String?>(null)

        fun keyFingerprint(apiKey: String): String {
            val clean = apiKey.trim()
            if (clean.isBlank()) return "empty"
            return "${clean.takeLast(4)}_${clean.hashCode().toUInt().toString(16)}"
        }

        internal fun slotKey(modelName: String, apiKey: String): String =
            "$modelName#${apiKey.hashCode()}"

        internal fun isSlotCoolingDown(
            modelName: String,
            apiKey: String,
            nowMs: Long = System.currentTimeMillis()
        ): Boolean {
            val until = slotCooldownUntilMs[slotKey(modelName, apiKey)] ?: return false
            if (until <= nowMs) {
                slotCooldownUntilMs.remove(slotKey(modelName, apiKey))
                return false
            }
            return true
        }

        internal fun markSlotCooldown(
            modelName: String,
            apiKey: String,
            durationMs: Long,
            nowMs: Long = System.currentTimeMillis()
        ) {
            slotCooldownUntilMs[slotKey(modelName, apiKey)] = nowMs + durationMs
            if (preferredFastModel.get() == modelName) {
                preferredFastModel.compareAndSet(modelName, null)
            }
        }

        internal fun markSlotHealthy(modelName: String, apiKey: String) {
            slotCooldownUntilMs.remove(slotKey(modelName, apiKey))
            preferredFastModel.set(modelName)
        }

        internal fun orderKeysByHealth(
            modelName: String,
            keyPool: List<String>,
            nowMs: Long = System.currentTimeMillis()
        ): List<String> {
            val (cooling, healthy) = keyPool.partition { isSlotCoolingDown(modelName, it, nowMs) }
            return healthy + cooling
        }

        fun mergeUniqueKeyPool(primaryKey: String?, extraKeys: List<String>): List<String> {
            val pool = linkedSetOf<String>()
            val cleanPrimary = primaryKey?.trim().orEmpty()
            if (cleanPrimary.isNotBlank() && cleanPrimary != "MY_GEMINI_API_KEY") {
                pool.add(cleanPrimary)
            }
            extraKeys.forEach { key ->
                val trimmed = key.trim()
                if (trimmed.length >= 20 && !trimmed.contains(" ")) {
                    pool.add(trimmed)
                }
            }
            return pool.toList()
        }

        fun clampQuizCount(count: Int): Int = count.coerceIn(1, MAX_QUIZ_QUESTIONS)

        private val RETRY_IN_SECONDS_REGEX = Regex(
            """Please retry in\s+(?:(\d+)h\s*)?(?:(\d+)m\s*)?([0-9]+(?:\.[0-9]+)?)s""",
            RegexOption.IGNORE_CASE
        )
        private val RETRY_DELAY_JSON_REGEX = Regex("""([0-9]+(?:\.[0-9]+)?)s""")

        private val errorJsonAdapter by lazy {
            com.squareup.moshi.Moshi.Builder().build()
                .adapter(Map::class.java)
        }

        fun parsePosterErrorInfo(
            modelId: String,
            httpStatus: Int,
            rawBody: String,
            fallbackMessage: String = "",
            suggestedFallback: PosterImageModel? = null,
            nowEpochMs: Long = System.currentTimeMillis()
        ): PosterErrorInfo {
            var errorStatus = ""
            var errorMessage = fallbackMessage
            var jsonRetrySeconds: Int? = null

            if (rawBody.isNotBlank()) {
                try {
                    val root = errorJsonAdapter.fromJson(rawBody)
                    val errObj = root?.get("error") as? Map<*, *>
                    if (errObj != null) {
                        errorStatus = (errObj["status"] as? String).orEmpty()
                        val msg = (errObj["message"] as? String).orEmpty()
                        if (msg.isNotBlank()) errorMessage = msg
                        val details = errObj["details"] as? List<*>
                        if (details != null) {
                            for (entry in details) {
                                val item = entry as? Map<*, *> ?: continue
                                val retryDelay = (item["retryDelay"] as? String).orEmpty()
                                if (retryDelay.isNotBlank()) {
                                    RETRY_DELAY_JSON_REGEX.find(retryDelay)?.let { m ->
                                        jsonRetrySeconds = kotlin.math.ceil(m.groupValues[1].toDouble()).toInt()
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Keep safe fallbackMessage instead of dumping raw body
                }
            }

            val redactedMsg = GeminiConfig.redactSensitive(errorMessage)
            val parsedRetrySeconds = parseRetryAfterSeconds(redactedMsg) ?: jsonRetrySeconds
            val lower = redactedMsg.lowercase()
            val isQuota = httpStatus == 429 ||
                errorStatus.equals("RESOURCE_EXHAUSTED", ignoreCase = true) ||
                "resource_exhausted" in lower ||
                "quota" in lower ||
                "rate limit" in lower

            val humanReason = when {
                isQuota && ("limit: 0" in lower || "free_tier" in lower || "free tier" in lower) ->
                    "Free Tier image quota exhausted (limit: 0) for this model."
                isQuota ->
                    "Rate limit or quota reached for this image model. Wait briefly or try another model."
                httpStatus == 404 ->
                    "Selected image model is unavailable for this API key. Switch to a fallback model."
                httpStatus in setOf(401, 403) ->
                    "API key is unauthorized or missing image generation access."
                else -> redactedMsg.lineSequence().firstOrNull()?.take(180)
                    ?.ifBlank { "Image generation failed (HTTP $httpStatus)." }
                    ?: "Image generation failed (HTTP $httpStatus)."
            }

            return PosterErrorInfo(
                modelName = modelId,
                reason = humanReason,
                isQuotaOrRateLimit = isQuota,
                retryAfterSeconds = parsedRetrySeconds,
                retryUntilEpochMs = parsedRetrySeconds?.takeIf { it > 0 }?.let { nowEpochMs + it * 1000L },
                suggestedFallbackModel = suggestedFallback
            )
        }

        fun parseRetryCooldownMs(rawBody: String, fallbackMessage: String = ""): Long {
            val fromMsg = parseRetryAfterSeconds(fallbackMessage)
            val fromBody = parseRetryAfterSeconds(rawBody)
            val secs = fromMsg ?: fromBody
            if (secs != null && secs > 0) {
                return (secs * 1000L).coerceIn(5_000L, 24L * 3600_000L)
            }
            val combined = "$fallbackMessage $rawBody".lowercase()
            return if ("perday" in combined || "per day" in combined || "limit: 20" in combined || "daily" in combined) {
                COOLDOWN_DAILY_QUOTA_MS
            } else {
                COOLDOWN_QUOTA_MS
            }
        }

        fun parseRetryAfterSeconds(text: String): Int? {
            val match = RETRY_IN_SECONDS_REGEX.find(text) ?: return null
            val hours = match.groupValues[1].toIntOrNull() ?: 0
            val minutes = match.groupValues[2].toIntOrNull() ?: 0
            val seconds = match.groupValues[3].toDoubleOrNull() ?: 0.0
            return (hours * 3600) + (minutes * 60) + kotlin.math.ceil(seconds).toInt()
        }
    }
}
