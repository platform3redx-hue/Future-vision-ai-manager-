package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.studioSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fv_studio_settings"
)

data class StudioSettings(
    val extraGeminiKeys: List<String> = emptyList(),
    val enablePollinationsFallback: Boolean = true,
    val huggingFaceToken: String = "",
    val customTelegramBaseUrl: String = TelegramConfig.DEFAULT_API_HOST,
    val schedulerWebhookUrl: String = "",
    val dailyPosterDate: String = "",
    val dailyPosterCount: Int = 0,
    val lastPosterProviderLabel: String = ""
) {
    fun todayPosterCount(today: String = StudioSettingsStore.todayDateKey()): Int =
        if (dailyPosterDate == today) dailyPosterCount else 0

    fun effectiveTelegramBaseUrl(): String =
        TelegramConfig.normalizeBaseUrl(customTelegramBaseUrl)
            .getOrDefault(TelegramConfig.DEFAULT_API_HOST)
}

/**
 * Local device preferences for:
 * - Optional extra Gemini API keys (round-robin rotation pool on quota exhaustion)
 * - Secondary free/BYOK image fallback providers (Pollinations Free & optional Hugging Face token)
 * - Custom / Local Telegram Bot API Base URL (defaults to https://api.telegram.org)
 * - Optional server/cron webhook endpoint for scheduled uploads
 * - Daily AI poster generation counter & last provider badge
 */
class StudioSettingsStore(private val context: Context) {

    private val moshi = Moshi.Builder().build()
    private val stringListAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java)
    )

    private object Keys {
        val EXTRA_GEMINI_KEYS_JSON = stringPreferencesKey("extra_gemini_keys_json")
        val ENABLE_POLLINATIONS = booleanPreferencesKey("enable_pollinations_fallback")
        val HF_TOKEN = stringPreferencesKey("huggingface_token")
        val CUSTOM_TG_BASE_URL = stringPreferencesKey("custom_telegram_base_url")
        val SCHEDULER_WEBHOOK_URL = stringPreferencesKey("scheduler_webhook_url")
        val DAILY_POSTER_DATE = stringPreferencesKey("daily_poster_date")
        val DAILY_POSTER_COUNT = intPreferencesKey("daily_poster_count")
        val LAST_POSTER_PROVIDER = stringPreferencesKey("last_poster_provider")
    }

    val settings: Flow<StudioSettings> = context.studioSettingsDataStore.data.map { prefs ->
        val rawKeysJson = prefs[Keys.EXTRA_GEMINI_KEYS_JSON].orEmpty()
        val parsedKeys = if (rawKeysJson.isNotBlank()) {
            try {
                stringListAdapter.fromJson(rawKeysJson).orEmpty().map { it.trim() }.filter { it.isNotBlank() }
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }
        StudioSettings(
            extraGeminiKeys = parsedKeys,
            enablePollinationsFallback = prefs[Keys.ENABLE_POLLINATIONS] ?: true,
            huggingFaceToken = prefs[Keys.HF_TOKEN].orEmpty().trim(),
            customTelegramBaseUrl = prefs[Keys.CUSTOM_TG_BASE_URL]
                ?.takeIf { it.isNotBlank() }
                ?: TelegramConfig.DEFAULT_API_HOST,
            schedulerWebhookUrl = prefs[Keys.SCHEDULER_WEBHOOK_URL].orEmpty().trim(),
            dailyPosterDate = prefs[Keys.DAILY_POSTER_DATE].orEmpty(),
            dailyPosterCount = prefs[Keys.DAILY_POSTER_COUNT] ?: 0,
            lastPosterProviderLabel = prefs[Keys.LAST_POSTER_PROVIDER].orEmpty()
        )
    }

    suspend fun addExtraGeminiKey(rawKey: String): Result<Unit> {
        val clean = rawKey.trim()
        if (clean.length < 20 || clean.contains(" ")) {
            return Result.failure(IllegalArgumentException("Enter a valid Gemini API key (no spaces)."))
        }
        context.studioSettingsDataStore.edit { prefs ->
            val current = readKeysFromPrefs(prefs)
            if (clean !in current) {
                prefs[Keys.EXTRA_GEMINI_KEYS_JSON] = stringListAdapter.toJson(current + clean)
            }
        }
        return Result.success(Unit)
    }

    suspend fun removeExtraGeminiKey(keyToRemove: String) {
        context.studioSettingsDataStore.edit { prefs ->
            val updated = readKeysFromPrefs(prefs).filterNot { it == keyToRemove }
            prefs[Keys.EXTRA_GEMINI_KEYS_JSON] = stringListAdapter.toJson(updated)
        }
    }

    suspend fun saveProviderSettings(
        enablePollinationsFallback: Boolean,
        huggingFaceToken: String,
        customTelegramBaseUrl: String,
        schedulerWebhookUrl: String
    ): Result<Unit> {
        val normalizedTg = TelegramConfig.normalizeBaseUrl(customTelegramBaseUrl).getOrElse {
            return Result.failure(it)
        }
        val cleanWebhook = schedulerWebhookUrl.trim().trimEnd('/')
        if (cleanWebhook.isNotBlank()) {
            TelegramConfig.validateHttpUrl(cleanWebhook, "Scheduler Webhook URL").getOrElse {
                return Result.failure(it)
            }
        }
        context.studioSettingsDataStore.edit { prefs ->
            prefs[Keys.ENABLE_POLLINATIONS] = enablePollinationsFallback
            val cleanHf = huggingFaceToken.trim()
            if (cleanHf.isBlank()) prefs.remove(Keys.HF_TOKEN) else prefs[Keys.HF_TOKEN] = cleanHf
            prefs[Keys.CUSTOM_TG_BASE_URL] = normalizedTg
            if (cleanWebhook.isBlank()) {
                prefs.remove(Keys.SCHEDULER_WEBHOOK_URL)
            } else {
                prefs[Keys.SCHEDULER_WEBHOOK_URL] = cleanWebhook
            }
        }
        return Result.success(Unit)
    }

    suspend fun recordPosterGenerated(providerLabel: String) {
        val today = todayDateKey()
        context.studioSettingsDataStore.edit { prefs ->
            val existingDate = prefs[Keys.DAILY_POSTER_DATE].orEmpty()
            val nextCount = if (existingDate == today) {
                (prefs[Keys.DAILY_POSTER_COUNT] ?: 0) + 1
            } else {
                1
            }
            prefs[Keys.DAILY_POSTER_DATE] = today
            prefs[Keys.DAILY_POSTER_COUNT] = nextCount
            prefs[Keys.LAST_POSTER_PROVIDER] = providerLabel
        }
    }

    private fun readKeysFromPrefs(prefs: Preferences): List<String> {
        val raw = prefs[Keys.EXTRA_GEMINI_KEYS_JSON].orEmpty()
        if (raw.isBlank()) return emptyList()
        return try {
            stringListAdapter.fromJson(raw).orEmpty().map { it.trim() }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        fun todayDateKey(nowMs: Long = System.currentTimeMillis()): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            return fmt.format(Date(nowMs))
        }

        fun maskKey(raw: String): String {
            val clean = raw.trim()
            if (clean.isBlank()) return ""
            return if (clean.length <= 6) "••••" else "••••${clean.takeLast(4)}"
        }
    }
}
