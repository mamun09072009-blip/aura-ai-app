package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.PreferredLanguage
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.auraPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aura_user_preferences"
)

data class UserPreferences(
    val userName: String = "Friend",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val preferredLanguage: PreferredLanguage = PreferredLanguage.BILINGUAL,
    val voiceAutoSpeak: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PREFERRED_LANGUAGE = stringPreferencesKey("preferred_language")
        val VOICE_AUTO_SPEAK = booleanPreferencesKey("voice_auto_speak")
    }

    val preferences: Flow<UserPreferences> = context.auraPrefsDataStore.data.map { prefs ->
        UserPreferences(
            userName = prefs[Keys.USER_NAME]?.takeIf { it.isNotBlank() } ?: "Friend",
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            preferredLanguage = PreferredLanguage.fromKey(prefs[Keys.PREFERRED_LANGUAGE]),
            voiceAutoSpeak = prefs[Keys.VOICE_AUTO_SPEAK] ?: false
        )
    }

    suspend fun setUserName(name: String) {
        val cleaned = name.trim().ifEmpty { "Friend" }
        context.auraPrefsDataStore.edit { it[Keys.USER_NAME] = cleaned }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.auraPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setPreferredLanguage(language: PreferredLanguage) {
        context.auraPrefsDataStore.edit { it[Keys.PREFERRED_LANGUAGE] = language.key }
    }

    suspend fun setVoiceAutoSpeak(enabled: Boolean) {
        context.auraPrefsDataStore.edit { it[Keys.VOICE_AUTO_SPEAK] = enabled }
    }
}
