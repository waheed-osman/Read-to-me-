package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ReaderSurfaceTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "eqrali_prefs")

data class ReaderSettings(
    val defaultLanguageCode: String = "auto",
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val autoDetectLanguage: Boolean = true,
    val fontSizeSp: Int = 18,
    val surfaceTheme: ReaderSurfaceTheme = ReaderSurfaceTheme.PAPER,
    val floatingLanguageCode: String = "auto",
    val floatingBubbleOpacity: Float = 0.94f,
    val floatingBubbleScale: Float = 1.0f,
    val floatingEnabledRequested: Boolean = false
)

class ReaderPreferences(private val context: Context) {
    private object Keys {
        val DEFAULT_LANG = stringPreferencesKey("default_language_code")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val AUTO_DETECT = booleanPreferencesKey("auto_detect_language")
        val FONT_SIZE_SP = intPreferencesKey("font_size_sp")
        val SURFACE_THEME = stringPreferencesKey("surface_theme")
        val FLOATING_LANG = stringPreferencesKey("floating_language_code")
        val FLOATING_OPACITY = floatPreferencesKey("floating_bubble_opacity")
        val FLOATING_SCALE = floatPreferencesKey("floating_bubble_scale")
        val FLOATING_ENABLED = booleanPreferencesKey("floating_enabled_requested")
    }

    val settingsFlow: Flow<ReaderSettings> = context.dataStore.data.map { prefs ->
        val themeName = prefs[Keys.SURFACE_THEME] ?: ReaderSurfaceTheme.PAPER.name
        val theme = runCatching { ReaderSurfaceTheme.valueOf(themeName) }
            .getOrDefault(ReaderSurfaceTheme.PAPER)
        ReaderSettings(
            defaultLanguageCode = prefs[Keys.DEFAULT_LANG] ?: "auto",
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
            speechPitch = prefs[Keys.SPEECH_PITCH] ?: 1.0f,
            autoDetectLanguage = prefs[Keys.AUTO_DETECT] ?: true,
            fontSizeSp = prefs[Keys.FONT_SIZE_SP] ?: 18,
            surfaceTheme = theme,
            floatingLanguageCode = prefs[Keys.FLOATING_LANG] ?: "auto",
            floatingBubbleOpacity = prefs[Keys.FLOATING_OPACITY] ?: 0.94f,
            floatingBubbleScale = prefs[Keys.FLOATING_SCALE] ?: 1.0f,
            floatingEnabledRequested = prefs[Keys.FLOATING_ENABLED] ?: false
        )
    }

    suspend fun setDefaultLanguage(code: String) {
        context.dataStore.edit { it[Keys.DEFAULT_LANG] = code }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.dataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.5f, 2.2f) }
    }

    suspend fun setSpeechPitch(pitch: Float) {
        context.dataStore.edit { it[Keys.SPEECH_PITCH] = pitch.coerceIn(0.6f, 1.6f) }
    }

    suspend fun setAutoDetectLanguage(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_DETECT] = enabled }
    }

    suspend fun setFontSizeSp(sizeSp: Int) {
        context.dataStore.edit { it[Keys.FONT_SIZE_SP] = sizeSp.coerceIn(14, 30) }
    }

    suspend fun setSurfaceTheme(theme: ReaderSurfaceTheme) {
        context.dataStore.edit { it[Keys.SURFACE_THEME] = theme.name }
    }

    suspend fun setFloatingLanguage(code: String) {
        context.dataStore.edit { it[Keys.FLOATING_LANG] = code }
    }

    suspend fun setFloatingBubbleOpacity(opacity: Float) {
        context.dataStore.edit { it[Keys.FLOATING_OPACITY] = opacity.coerceIn(0.45f, 1.0f) }
    }

    suspend fun setFloatingBubbleScale(scale: Float) {
        context.dataStore.edit { it[Keys.FLOATING_SCALE] = scale.coerceIn(0.8f, 1.35f) }
    }

    suspend fun setFloatingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FLOATING_ENABLED] = enabled }
    }
}
