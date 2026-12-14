package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.connectionSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fv_connection_settings"
)

data class SavedGroupConnection(
    val chatId: String = "",
    val groupName: String = ""
)

/**
 * Stores ONLY the non-sensitive Telegram group connection setting (Chat ID and Group Name).
 * Never stores bot tokens, API keys, generated notices, MCQ questions, or poll content.
 */
class ConnectionSettingsStore(private val context: Context) {

    private object Keys {
        val SELECTED_CHAT_ID = stringPreferencesKey("selected_telegram_chat_id")
        val SELECTED_GROUP_NAME = stringPreferencesKey("selected_telegram_group_name")
    }

    val savedConnection: Flow<SavedGroupConnection> =
        context.connectionSettingsDataStore.data.map { prefs ->
            SavedGroupConnection(
                chatId = prefs[Keys.SELECTED_CHAT_ID].orEmpty(),
                groupName = prefs[Keys.SELECTED_GROUP_NAME].orEmpty()
            )
        }

    suspend fun saveSelectedGroup(chatId: String, groupName: String) {
        val cleanId = chatId.trim()
        val cleanName = groupName.trim()
        context.connectionSettingsDataStore.edit { prefs ->
            if (cleanId.isBlank()) {
                prefs.remove(Keys.SELECTED_CHAT_ID)
                prefs.remove(Keys.SELECTED_GROUP_NAME)
            } else {
                prefs[Keys.SELECTED_CHAT_ID] = cleanId
                if (cleanName.isNotBlank()) {
                    prefs[Keys.SELECTED_GROUP_NAME] = cleanName
                } else {
                    prefs.remove(Keys.SELECTED_GROUP_NAME)
                }
            }
        }
    }
}
