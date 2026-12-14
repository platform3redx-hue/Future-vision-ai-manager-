package com.example.data

import com.example.BuildConfig

object GeminiConfig {
    private const val API_KEY_PLACEHOLDER = "MY_GEMINI_API_KEY"

    fun apiKey(): String = BuildConfig.GEMINI_API_KEY.trim()

    fun isConfigured(): Boolean {
        val key = apiKey()
        return key.isNotBlank() && key != API_KEY_PLACEHOLDER
    }

    fun redactSensitive(raw: String?): String {
        val rawStr = raw.orEmpty()
        val key = apiKey()
        var sanitized = rawStr
        if (key.isNotBlank() && key != API_KEY_PLACEHOLDER) {
            sanitized = sanitized.replace(key, "[REDACTED_GEMINI_KEY]")
        }
        return sanitized.replace(Regex("AIza[0-9A-Za-z_-]{20,}"), "[REDACTED_GEMINI_KEY]")
    }
}
