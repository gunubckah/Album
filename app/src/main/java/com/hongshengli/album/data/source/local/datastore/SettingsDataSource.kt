package com.hongshengli.album.data.source.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class SettingsDataSource @Inject constructor(
    private val context: Context
) {
    companion object {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")
        val DEFAULT_VIEW = stringPreferencesKey("default_view")
        val VIDEO_AUTO_PLAY = stringPreferencesKey("video_auto_play")
    }

    val themeMode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[THEME_MODE] ?: "system"
    }

    val gridColumns: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[GRID_COLUMNS] ?: 3
    }

    val defaultView: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[DEFAULT_VIEW] ?: "albums"
    }

    val videoAutoPlay: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[VIDEO_AUTO_PLAY] ?: "never"
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { prefs ->
            prefs[THEME_MODE] = mode
        }
    }

    suspend fun setGridColumns(columns: Int) {
        context.dataStore.edit { prefs ->
            prefs[GRID_COLUMNS] = columns
        }
    }

    suspend fun setDefaultView(view: String) {
        context.dataStore.edit { prefs ->
            prefs[DEFAULT_VIEW] = view
        }
    }

    suspend fun setVideoAutoPlay(mode: String) {
        context.dataStore.edit { prefs ->
            prefs[VIDEO_AUTO_PLAY] = mode
        }
    }
}
