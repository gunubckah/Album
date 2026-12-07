package com.hongshengli.album.ui.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hongshengli.album.domain.model.Media
import com.hongshengli.album.domain.model.MediaType
import com.hongshengli.album.domain.usecase.GetMediaStreamUseCase
import com.hongshengli.album.ui.common.UiState
import com.hongshengli.album.utils.DateUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TimelineGroup(
    val dateHeader: String,
    val mediaList: List<Media>
)

@HiltViewModel
class TimelineViewModel @Inject constructor(
    private val getMediaStreamUseCase: GetMediaStreamUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState<List<TimelineGroup>>>(UiState.Loading)
    val uiState: StateFlow<UiState<List<TimelineGroup>>> = _uiState

    init {
        loadTimeline()
    }

    fun loadTimeline() {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            getMediaStreamUseCase(MediaType.ALL)
                .catch { e ->
                    _uiState.value = UiState.Error(e.message ?: "加载时间线失败")
                }
                .collect { mediaList ->
                    val groups = mediaList
                        .groupBy { DateUtils.formatDateHeader(it.dateAdded) }
                        .map { (header, list) -> TimelineGroup(header, list) }
                    _uiState.value = UiState.Success(groups)
                }
        }
    }
}
