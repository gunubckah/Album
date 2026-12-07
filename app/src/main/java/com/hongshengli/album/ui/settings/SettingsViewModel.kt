package com.hongshengli.album.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hongshengli.album.data.source.local.datastore.SettingsDataSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsDataSource: SettingsDataSource
) : ViewModel() {

    val themeMode: StateFlow<String> = settingsDataSource.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "system")

    val gridColumns: StateFlow<Int> = settingsDataSource.gridColumns
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 3)

    val defaultView: StateFlow<String> = settingsDataSource.defaultView
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "albums")

    val videoAutoPlay: StateFlow<String> = settingsDataSource.videoAutoPlay
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "never")

    fun setThemeMode(mode: String) {
        viewModelScope.launch { settingsDataSource.setThemeMode(mode) }
    }

    fun setGridColumns(columns: Int) {
        viewModelScope.launch { settingsDataSource.setGridColumns(columns) }
    }

    fun setDefaultView(view: String) {
        viewModelScope.launch { settingsDataSource.setDefaultView(view) }
    }

    fun setVideoAutoPlay(mode: String) {
        viewModelScope.launch { settingsDataSource.setVideoAutoPlay(mode) }
    }
}
