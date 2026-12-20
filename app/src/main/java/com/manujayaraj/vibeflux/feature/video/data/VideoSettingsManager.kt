package com.manujayaraj.vibeflux.feature.video.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "video_settings")

class VideoSettingsManager(private val context: Context) {

    companion object {
        val SCAN_HIDDEN_AND_NO_MEDIA = booleanPreferencesKey("scan_hidden_no_media")
        val EXCLUDED_FOLDER_PATHS = stringSetPreferencesKey("excluded_folder_paths")
        val DOUBLE_TAP_SEEK_SECONDS = intPreferencesKey("double_tap_seek_seconds")
        val BACKGROUND_AUDIO_ENABLED = booleanPreferencesKey("background_audio_enabled")
        val AUDIO_BOOST_PERCENT = intPreferencesKey("audio_boost_percent")
        val NIGHT_MODE_ENABLED = booleanPreferencesKey("night_mode_enabled")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val IS_GRID_VIEW = booleanPreferencesKey("is_grid_view")
        val SUBTITLE_FONT_SIZE_SP = floatPreferencesKey("subtitle_font_size_sp")
        val SUBTITLE_TEXT_COLOR = intPreferencesKey("subtitle_text_color")
        val SUBTITLE_BG_OPACITY = floatPreferencesKey("subtitle_bg_opacity")
        val RECENT_STREAM_URLS = stringPreferencesKey("recent_stream_urls")
    }

    val scanHiddenAndNoMedia: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[SCAN_HIDDEN_AND_NO_MEDIA] ?: false
    }

    val excludedFolderPaths: Flow<Set<String>> = context.dataStore.data.map { preferences ->
        preferences[EXCLUDED_FOLDER_PATHS] ?: emptySet()
    }

    val doubleTapSeekSeconds: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[DOUBLE_TAP_SEEK_SECONDS] ?: 5
    }

    val backgroundAudioEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[BACKGROUND_AUDIO_ENABLED] ?: true
    }

    val audioBoostPercent: Flow<Int> = context.dataStore.data.map { preferences ->
        (preferences[AUDIO_BOOST_PERCENT] ?: 0).coerceIn(0, 200)
    }

    val nightModeEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[NIGHT_MODE_ENABLED] ?: false
    }

    val amoledBlack: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[AMOLED_BLACK] ?: false
    }

    val isGridView: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[IS_GRID_VIEW] ?: false
    }

    val subtitleFontSizeSp: Flow<Float> = context.dataStore.data.map { preferences ->
        (preferences[SUBTITLE_FONT_SIZE_SP] ?: 18f).coerceIn(12f, 32f)
    }

    val subtitleTextColor: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[SUBTITLE_TEXT_COLOR] ?: android.graphics.Color.WHITE
    }

    val subtitleBgOpacity: Flow<Float> = context.dataStore.data.map { preferences ->
        (preferences[SUBTITLE_BG_OPACITY] ?: 0.6f).coerceIn(0f, 1f)
    }

    val recentStreamUrls: Flow<List<String>> = context.dataStore.data.map { preferences ->
        preferences[RECENT_STREAM_URLS]
            ?.split("\n")
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    }

    suspend fun setScanHidden(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SCAN_HIDDEN_AND_NO_MEDIA] = enabled
        }
    }

    suspend fun excludeFolderPath(path: String) {
        context.dataStore.edit { preferences ->
            val current = preferences[EXCLUDED_FOLDER_PATHS] ?: emptySet()
            preferences[EXCLUDED_FOLDER_PATHS] = current + path
        }
    }

    suspend fun removeExcludedPath(path: String) {
        context.dataStore.edit { preferences ->
            val current = preferences[EXCLUDED_FOLDER_PATHS] ?: emptySet()
            preferences[EXCLUDED_FOLDER_PATHS] = current - path
        }
    }

    suspend fun setDoubleTapSeek(seconds: Int) {
        context.dataStore.edit { preferences ->
            preferences[DOUBLE_TAP_SEEK_SECONDS] = seconds
        }
    }

    suspend fun setBackgroundAudioEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[BACKGROUND_AUDIO_ENABLED] = enabled
        }
    }

    suspend fun setAudioBoostPercent(percent: Int) {
        context.dataStore.edit { preferences ->
            preferences[AUDIO_BOOST_PERCENT] = percent.coerceIn(0, 200)
        }
    }

    suspend fun setNightModeEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[NIGHT_MODE_ENABLED] = enabled
        }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[AMOLED_BLACK] = enabled
        }
    }

    suspend fun setGridView(isGrid: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[IS_GRID_VIEW] = isGrid
        }
    }

    suspend fun setSubtitleFontSizeSp(sizeSp: Float) {
        context.dataStore.edit { preferences ->
            preferences[SUBTITLE_FONT_SIZE_SP] = sizeSp.coerceIn(12f, 32f)
        }
    }

    suspend fun setSubtitleTextColor(color: Int) {
        context.dataStore.edit { preferences ->
            preferences[SUBTITLE_TEXT_COLOR] = color
        }
    }

    suspend fun setSubtitleBgOpacity(opacity: Float) {
        context.dataStore.edit { preferences ->
            preferences[SUBTITLE_BG_OPACITY] = opacity.coerceIn(0f, 1f)
        }
    }

    suspend fun addRecentStreamUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return
        context.dataStore.edit { preferences ->
            val current = preferences[RECENT_STREAM_URLS]
                ?.split("\n")
                ?.filter { it.isNotBlank() }
                ?: emptyList()
            val updated = (listOf(trimmed) + current.filterNot { it == trimmed }).take(10)
            preferences[RECENT_STREAM_URLS] = updated.joinToString("\n")
        }
    }

    suspend fun clearRecentStreamUrls() {
        context.dataStore.edit { preferences ->
            preferences.remove(RECENT_STREAM_URLS)
        }
    }
}
