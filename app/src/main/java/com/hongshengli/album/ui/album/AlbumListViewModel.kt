package com.hongshengli.album.ui.album

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hongshengli.album.domain.model.Album
import com.hongshengli.album.domain.usecase.GetAlbumsUseCase
import com.hongshengli.album.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AlbumListViewModel @Inject constructor(
    private val getAlbumsUseCase: GetAlbumsUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState<List<Album>>>(UiState.Loading)
    val uiState: StateFlow<UiState<List<Album>>> = _uiState

    enum class SortMode { DATE, COUNT }
    private var currentSort = SortMode.DATE
    private var loadJob: Job? = null

    fun loadAlbums() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.value = UiState.Loading
            val flow = when (currentSort) {
                SortMode.DATE -> getAlbumsUseCase.sortedByDate()
                SortMode.COUNT -> getAlbumsUseCase.sortedByCount()
            }
            flow.catch { e ->
                _uiState.value = UiState.Error(e.message ?: "加载相册失败")
            }.collect { albums ->
                _uiState.value = UiState.Success(albums)
            }
        }
    }

    fun setSortMode(mode: SortMode) {
        if (currentSort != mode) {
            currentSort = mode
            loadAlbums()
        }
    }
}
