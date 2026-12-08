package com.hongshengli.album.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hongshengli.album.domain.model.Media
import com.hongshengli.album.domain.usecase.SearchMediaUseCase
import com.hongshengli.album.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val searchMediaUseCase: SearchMediaUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState<List<Media>>>(UiState.Success(emptyList()))
    val uiState: StateFlow<UiState<List<Media>>> = _uiState

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    private var searchJob: Job? = null

    /** 返回搜索页时恢复上一次列表位置，避免总是跳回第一行。 */
    var lastScrollPosition: Int = 0

    fun onQueryChanged(newQuery: String) {
        _query.value = newQuery
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(500) // debounce
            if (newQuery.isBlank()) {
                _uiState.value = UiState.Success(emptyList())
                return@launch
            }
            _uiState.value = UiState.Loading
            searchMediaUseCase(newQuery)
                .catch { e ->
                    _uiState.value = UiState.Error(e.message ?: "搜索失败")
                }
                .collect { results ->
                    _uiState.value = UiState.Success(results)
                }
        }
    }

    fun clearQuery() {
        _query.value = ""
        _uiState.value = UiState.Success(emptyList())
    }
}
