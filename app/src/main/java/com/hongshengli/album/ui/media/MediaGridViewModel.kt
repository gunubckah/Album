package com.hongshengli.album.ui.media

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hongshengli.album.domain.model.Album
import com.hongshengli.album.domain.model.Media
import com.hongshengli.album.domain.model.MediaType
import com.hongshengli.album.domain.usecase.DeleteMediaUseCase
import com.hongshengli.album.domain.usecase.GetMediaByAlbumUseCase
import com.hongshengli.album.domain.usecase.GetMediaStreamUseCase
import com.hongshengli.album.domain.usecase.MoveToTrashUseCase
import com.hongshengli.album.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MediaGridViewModel @Inject constructor(
    private val getMediaStreamUseCase: GetMediaStreamUseCase,
    private val getMediaByAlbumUseCase: GetMediaByAlbumUseCase,
    private val deleteMediaUseCase: DeleteMediaUseCase,
    private val moveToTrashUseCase: MoveToTrashUseCase,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState<List<Media>>>(UiState.Loading)
    val uiState: StateFlow<UiState<List<Media>>> = _uiState

    private val _isMultiSelectMode = MutableStateFlow(false)
    val isMultiSelectMode: StateFlow<Boolean> = _isMultiSelectMode

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds

    private val _mediaTypeFilter = MutableStateFlow(MediaType.ALL)
    val mediaTypeFilter: StateFlow<MediaType> = _mediaTypeFilter

    private val bucketId: Long = savedStateHandle["bucketId"] ?: Album.ALL_PHOTOS_ID

    init {
        loadMedia()
    }

    fun loadMedia() {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            val flow = if (bucketId == Album.ALL_PHOTOS_ID) {
                getMediaStreamUseCase(_mediaTypeFilter.value)
            } else {
                getMediaByAlbumUseCase(bucketId, _mediaTypeFilter.value)
            }
            flow.catch { e ->
                _uiState.value = UiState.Error(e.message ?: "加载媒体失败")
            }.collect { mediaList ->
                _uiState.value = UiState.Success(mediaList)
            }
        }
    }

    fun setMediaTypeFilter(type: MediaType) {
        _mediaTypeFilter.value = type
        loadMedia()
    }

    fun toggleSelection(mediaId: Long) {
        val current = _selectedIds.value.toMutableSet()
        if (current.contains(mediaId)) {
            current.remove(mediaId)
        } else {
            current.add(mediaId)
        }
        _selectedIds.value = current

        if (current.isEmpty()) {
            _isMultiSelectMode.value = false
        }
    }

    fun enterMultiSelectMode(mediaId: Long) {
        _isMultiSelectMode.value = true
        _selectedIds.value = setOf(mediaId)
    }

    fun clearSelection() {
        _isMultiSelectMode.value = false
        _selectedIds.value = emptySet()
    }

    fun deleteSelected() {
        viewModelScope.launch {
            val ids = _selectedIds.value.toList()
            moveToTrashUseCase(ids)
            clearSelection()
            loadMedia()
        }
    }

    fun getSelectedMediaUris(): List<android.net.Uri> {
        val state = _uiState.value
        if (state is UiState.Success) {
            return state.data.filter { _selectedIds.value.contains(it.id) }.map { it.uri }
        }
        return emptyList()
    }
}
