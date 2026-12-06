package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppThemeMode
import com.example.data.model.LanguagePref
import com.example.data.model.ResponseStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.kadixDataStore: DataStore<Preferences> by preferencesDataStore(name = "kadix_preferences")

data class LocalAppPreferences(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val preferredLanguage: LanguagePref = LanguagePref.AUTO,
    val responseStyle: ResponseStyle = ResponseStyle.BALANCED,
    val voiceAutoSpeak: Boolean = false,
    val speechRate: Float = 1.0f,
    val onboardingCompleted: Boolean = false,
    val memoryConsentEnabled: Boolean = true
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PREFERRED_LANGUAGE = stringPreferencesKey("preferred_language")
        val RESPONSE_STYLE = stringPreferencesKey("response_style")
        val VOICE_AUTO_SPEAK = booleanPreferencesKey("voice_auto_speak")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val MEMORY_CONSENT_ENABLED = booleanPreferencesKey("memory_consent_enabled")
    }

    val preferencesFlow: Flow<LocalAppPreferences> = context.kadixDataStore.data.map { prefs ->
        LocalAppPreferences(
            themeMode = AppThemeMode.fromName(prefs[Keys.THEME_MODE]),
            preferredLanguage = LanguagePref.fromCode(prefs[Keys.PREFERRED_LANGUAGE]),
            responseStyle = ResponseStyle.fromCode(prefs[Keys.RESPONSE_STYLE]),
            voiceAutoSpeak = prefs[Keys.VOICE_AUTO_SPEAK] ?: false,
            speechRate = (prefs[Keys.SPEECH_RATE] ?: 1.0f).coerceIn(0.6f, 1.6f),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            memoryConsentEnabled = prefs[Keys.MEMORY_CONSENT_ENABLED] ?: true
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.kadixDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setPreferredLanguage(language: LanguagePref) {
        context.kadixDataStore.edit { it[Keys.PREFERRED_LANGUAGE] = language.code }
    }

    suspend fun setResponseStyle(style: ResponseStyle) {
        context.kadixDataStore.edit { it[Keys.RESPONSE_STYLE] = style.code }
    }

    suspend fun setVoiceAutoSpeak(enabled: Boolean) {
        context.kadixDataStore.edit { it[Keys.VOICE_AUTO_SPEAK] = enabled }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.kadixDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.6f) }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.kadixDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setMemoryConsentEnabled(enabled: Boolean) {
        context.kadixDataStore.edit { it[Keys.MEMORY_CONSENT_ENABLED] = enabled }
    }
}
