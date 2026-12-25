package com.example.data

import com.example.BuildConfig

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object TelegramConfig {
    const val DEFAULT_API_HOST = "https://api.telegram.org"
    private const val TOKEN_PLACEHOLDER = "YOUR_TELEGRAM_BOT_TOKEN"
    private const val CHAT_ID_PLACEHOLDER = "YOUR_TELEGRAM_CHAT_ID"

    private val ZERO_WIDTH_REGEX = Regex("[\\u200B-\\u200D\\uFEFF]")
    private val BOT_PREFIX_WITH_DIGITS_REGEX = Regex("^bot(?=\\d+:)", RegexOption.IGNORE_CASE)
    private val BOT_TOKEN_FORMAT_REGEX = Regex("^\\d+:[A-Za-z0-9_-]+$")
    private val SAFE_METHOD_REGEX = Regex("^[A-Za-z]+$")
    private val SUPERGROUP_NO_MINUS_REGEX = Regex("^100\\d{6,}$")
    private val NEGATIVE_NUMERIC_CHAT_ID_REGEX = Regex("^-\\d+$")
    private val USERNAME_CHAT_ID_REGEX = Regex("^@[A-Za-z][A-Za-z0-9_]{3,}$")
    private val POSITIVE_DIGITS_ONLY_REGEX = Regex("^\\d+$")

    /**
     * Trims whitespace/invisible characters, strips matching wrapping quotes,
     * and removes an accidental single leading "bot" prefix before `<digits>:`.
     * Never returns a redacted/masked string.
     */
    fun normalizeBotToken(raw: String): String {
        var cleaned = raw.replace(ZERO_WIDTH_REGEX, "").trim()
        if (cleaned.length >= 2 &&
            ((cleaned.startsWith('"') && cleaned.endsWith('"')) ||
                (cleaned.startsWith('\'') && cleaned.endsWith('\'')))
        ) {
            cleaned = cleaned.substring(1, cleaned.length - 1).trim()
        }
        cleaned = cleaned.replace(BOT_PREFIX_WITH_DIGITS_REGEX, "")
        return cleaned
    }

    /**
     * Returns the normalized real bot token from BuildConfig (never masked/redacted).
     */
    fun botToken(): String = normalizeBotToken(BuildConfig.TELEGRAM_BOT_TOKEN)

    fun isPlaceholderOrRedacted(token: String): Boolean {
        if (token.isBlank()) return true
        val upper = token.uppercase()
        return upper == TOKEN_PLACEHOLDER ||
            upper.contains("REDACTED") ||
            upper.contains("YOUR_TELEGRAM") ||
            upper.contains("YOUR_BOT_TOKEN")
    }

    fun isValidBotToken(rawToken: String): Boolean {
        val cleaned = normalizeBotToken(rawToken)
        return !isPlaceholderOrRedacted(cleaned) && BOT_TOKEN_FORMAT_REGEX.matches(cleaned)
    }

    fun botTokenValidationError(rawToken: String = BuildConfig.TELEGRAM_BOT_TOKEN): String? {
        val cleaned = normalizeBotToken(rawToken)
        return when {
            cleaned.isBlank() || cleaned.equals(TOKEN_PLACEHOLDER, ignoreCase = true) ->
                "TELEGRAM_BOT_TOKEN is missing. Add your real bot token in AI Studio Secrets (or GitHub Secrets) and rebuild."
            isPlaceholderOrRedacted(cleaned) ->
                "TELEGRAM_BOT_TOKEN contains a placeholder/redacted value instead of your real BotFather token. Replace it in Secrets and rebuild."
            !BOT_TOKEN_FORMAT_REGEX.matches(cleaned) ->
                "TELEGRAM_BOT_TOKEN format is invalid. Expected <digits>:<alphanumeric_token> without 'bot' prefix or extra characters."
            else -> null
        }
    }

    fun isBotTokenConfigured(): Boolean = isValidBotToken(BuildConfig.TELEGRAM_BOT_TOKEN)

    /**
     * Validates an http/https URL cleanly using OkHttp's RFC 3986 parser.
     */
    fun validateHttpUrl(rawUrl: String, fieldLabel: String = "URL"): Result<String> {
        val cleaned = rawUrl.replace(ZERO_WIDTH_REGEX, "").trim().trimEnd('/')
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("$fieldLabel cannot be empty."))
        }
        val parsed = cleaned.toHttpUrlOrNull()
            ?: return Result.failure(
                IllegalArgumentException("$fieldLabel is invalid. Use a valid http:// or https:// URL.")
            )
        if (parsed.scheme != "http" && parsed.scheme != "https") {
            return Result.failure(
                IllegalArgumentException("$fieldLabel must start with http:// or https://.")
            )
        }
        return Result.success(cleaned)
    }

    /**
     * Normalizes a Custom / Local Telegram Bot API Base URL (defaults to https://api.telegram.org).
     */
    fun normalizeBaseUrl(rawBaseUrl: String): Result<String> {
        val trimmed = rawBaseUrl.replace(ZERO_WIDTH_REGEX, "").trim()
        if (trimmed.isBlank()) return Result.success(DEFAULT_API_HOST)
        return validateHttpUrl(trimmed, "Telegram Bot API Base URL")
    }

    fun isCustomLocalBotApi(baseUrl: String): Boolean {
        val normalized = normalizeBaseUrl(baseUrl).getOrDefault(DEFAULT_API_HOST)
        return !normalized.equals(DEFAULT_API_HOST, ignoreCase = true)
    }

    /**
     * Builds an absolute Telegram Bot API URL cleanly (`<baseUrl>/bot<TOKEN>/<method>`).
     * Using an absolute URL prevents Retrofit/OkHttp RFC 3986 relative-path parsing from treating
     * `bot<digits>:` as a URI scheme and throwing "Malformed URL".
     */
    fun buildEndpointUrl(
        method: String,
        rawToken: String = BuildConfig.TELEGRAM_BOT_TOKEN,
        customBaseUrl: String = DEFAULT_API_HOST
    ): String {
        val validationError = botTokenValidationError(rawToken)
        if (validationError != null) {
            throw IllegalStateException(validationError)
        }
        val baseHost = normalizeBaseUrl(customBaseUrl).getOrElse { throw it }
        val cleanMethod = method.trim().trimStart('/')
        require(SAFE_METHOD_REGEX.matches(cleanMethod)) {
            "Invalid Telegram API method name."
        }
        val realToken = normalizeBotToken(rawToken)
        return "$baseHost/bot$realToken/$cleanMethod"
    }

    fun defaultChatId(): String = BuildConfig.TELEGRAM_CHAT_ID
        .replace(ZERO_WIDTH_REGEX, "")
        .trim()

    fun isDefaultChatIdConfigured(): Boolean {
        val chatId = defaultChatId()
        return chatId.isNotBlank() && !chatId.equals(CHAT_ID_PLACEHOLDER, ignoreCase = true)
    }

    /**
     * Normalizes supergroup/channel IDs entered without a leading minus (e.g. `1003710793935`
     * -> `-1003710793935`) and validates supported Telegram target Chat ID formats before
     * calling `getChat`, `sendMessage`, or `sendPoll`.
     */
    fun normalizeAndValidateChatId(rawChatId: String): Result<String> {
        val cleaned = rawChatId.replace(ZERO_WIDTH_REGEX, "").trim()
        if (cleaned.isBlank() || cleaned.equals(CHAT_ID_PLACEHOLDER, ignoreCase = true)) {
            return Result.failure(
                IllegalStateException(
                    "Target Telegram Chat ID is missing. Discover a group or enter a Chat ID (e.g. -1001234567890 or @channel)."
                )
            )
        }
        return when {
            SUPERGROUP_NO_MINUS_REGEX.matches(cleaned) -> Result.success("-$cleaned")
            NEGATIVE_NUMERIC_CHAT_ID_REGEX.matches(cleaned) -> Result.success(cleaned)
            USERNAME_CHAT_ID_REGEX.matches(cleaned) -> Result.success(cleaned)
            POSITIVE_DIGITS_ONLY_REGEX.matches(cleaned) -> Result.failure(
                IllegalArgumentException(
                    "Invalid group/channel Chat ID '$cleaned'. Supergroup and channel IDs must start with '-100' (e.g. -1003710793935), or use a public @username."
                )
            )
            else -> Result.failure(
                IllegalArgumentException(
                    "Invalid Telegram Chat ID format. Use a numeric group ID like -1001234567890 or a public @username."
                )
            )
        }
    }

    /**
     * Masks raw bot tokens ONLY for UI error messages and logs.
     * Never pass the output of this function into outbound HTTP URLs or request bodies.
     */
    fun redactSensitive(raw: String?): String {
        val rawStr = raw.orEmpty()
        if (rawStr.isEmpty()) return ""
        val token = botToken()
        var sanitized = rawStr
        if (isValidBotToken(token)) {
            sanitized = sanitized.replace(token, "[REDACTED_BOT_TOKEN]")
        }
        return sanitized.replace(Regex("bot[0-9]+:[A-Za-z0-9_-]+"), "bot[REDACTED]")
    }
}
