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
}
