package com.example.data

import com.example.BuildConfig

object TelegramConfig {
    private const val TOKEN_PLACEHOLDER = "YOUR_TELEGRAM_BOT_TOKEN"
    private const val CHAT_ID_PLACEHOLDER = "YOUR_TELEGRAM_CHAT_ID"

    fun botToken(): String = BuildConfig.TELEGRAM_BOT_TOKEN.trim()

    fun defaultChatId(): String = BuildConfig.TELEGRAM_CHAT_ID.trim()

    fun isBotTokenConfigured(): Boolean {
        val token = botToken()
        return token.isNotBlank() && token != TOKEN_PLACEHOLDER
    }

    fun isDefaultChatIdConfigured(): Boolean {
        val chatId = defaultChatId()
        return chatId.isNotBlank() && chatId != CHAT_ID_PLACEHOLDER
    }

    /**
     * Never expose raw bot token in error messages or logs.
     */
    fun redactSensitive(raw: String?): String {
        val rawStr = raw.orEmpty()
        val token = botToken()
        var sanitized = rawStr
        if (token.isNotBlank() && token != TOKEN_PLACEHOLDER) {
            sanitized = sanitized.replace(token, "[REDACTED_BOT_TOKEN]")
        }
        return sanitized.replace(Regex("bot[0-9]+:[A-Za-z0-9_-]+"), "bot[REDACTED]")
    }
}
