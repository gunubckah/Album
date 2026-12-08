package com.hongshengli.album.ui.viewer

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hongshengli.album.domain.model.Album
import com.hongshengli.album.domain.model.Media
import com.hongshengli.album.domain.model.MediaType
import com.hongshengli.album.domain.usecase.DeleteMediaUseCase
import com.hongshengli.album.domain.usecase.GetMediaByAlbumUseCase
import com.hongshengli.album.domain.usecase.GetMediaStreamUseCase
import com.hongshengli.album.domain.usecase.SearchMediaUseCase
import com.hongshengli.album.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ViewerViewModel @Inject constructor(
    private val getMediaStreamUseCase: GetMediaStreamUseCase,
    private val getMediaByAlbumUseCase: GetMediaByAlbumUseCase,
    private val searchMediaUseCase: SearchMediaUseCase,
    private val deleteMediaUseCase: DeleteMediaUseCase,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val bucketId: Long =
        savedStateHandle["bucketId"] ?: Album.ALL_PHOTOS_ID

    private val mediaType: MediaType = runCatching {
        MediaType.valueOf(savedStateHandle.get<String>("mediaType") ?: MediaType.ALL.name)
    }.getOrDefault(MediaType.ALL)

    val startIndex: Int = (savedStateHandle["startIndex"] ?: 0).coerceAtLeast(0)

    /**
     * 点击缩略图时同步带过来的 URI。预览页先用它铺满首帧，
     * 等 ViewPager 当前页解码完成后再淡出，避免进入时黑屏闪一下。
     */
    val startUri: Uri? = savedStateHandle.get<String>("startUri")
        ?.takeIf { it.isNotBlank() }
        ?.let(Uri::parse)

    /**
     * 从搜索结果进入时，预览列表必须复用同一搜索条件，
     * 否则会出现“点了第 3 张却打开全部照片第 3 张”的错位。
     */
    private val searchQuery: String? = savedStateHandle.get<String>("searchQuery")
        ?.takeIf { it.isNotBlank() }

    private val _uiState = MutableStateFlow<UiState<List<Media>>>(UiState.Loading)
    val uiState: StateFlow<UiState<List<Media>>> = _uiState

    private val _currentIndex = MutableStateFlow(startIndex)
    val currentIndex: StateFlow<Int> = _currentIndex

    init {
        loadMedia()
    }

    private fun loadMedia() {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            val flow = when {
                searchQuery != null -> searchMediaUseCase(searchQuery)
                bucketId == Album.ALL_PHOTOS_ID -> getMediaStreamUseCase(mediaType)
                else -> getMediaByAlbumUseCase(bucketId, mediaType)
            }

            flow.catch { error ->
                _uiState.value = UiState.Error(error.message ?: "加载照片失败")
            }.collect { mediaList ->
                _uiState.value = UiState.Success(mediaList)
            }
        }
    }

    fun setCurrentIndex(index: Int) {
        _currentIndex.value = index
    }

    fun currentMedia(): Media? {
        val list = (_uiState.value as? UiState.Success)?.data ?: return null
        return list.getOrNull(_currentIndex.value)
    }

    suspend fun deleteMedia(media: Media): Result<Unit> {
        return deleteMediaUseCase(media)
    }

    /**
     * 删除成功后先从当前列表移除，避免等待 MediaStore 观察者回调期间仍显示已删照片。
     * 删除的是当前页时，索引自动落到下一张；删除最后一张则回退到新的最后一张。
     */
    fun removeMedia(mediaId: Long) {
        val current = (_uiState.value as? UiState.Success)?.data ?: return
        val removedIndex = current.indexOfFirst { it.id == mediaId }
        if (removedIndex < 0) return

        val remaining = current.filterNot { it.id == mediaId }
        _uiState.value = UiState.Success(remaining)
        _currentIndex.value = if (remaining.isEmpty()) {
            0
        } else {
            _currentIndex.value.coerceIn(0, remaining.lastIndex)
        }
    }
}
