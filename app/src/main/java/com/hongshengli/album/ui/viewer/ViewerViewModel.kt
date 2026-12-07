package com.hongshengli.album.ui.viewer

import androidx.lifecycle.ViewModel
import com.hongshengli.album.domain.model.Media
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class ViewerViewModel @Inject constructor() : ViewModel() {

    private val _mediaList = MutableStateFlow<List<Media>>(emptyList())
    val mediaList: StateFlow<List<Media>> = _mediaList

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex

    private val _isImmersiveMode = MutableStateFlow(false)
    val isImmersiveMode: StateFlow<Boolean> = _isImmersiveMode

    fun setMediaList(list: List<Media>, startIndex: Int) {
        _mediaList.value = list
        _currentIndex.value = startIndex
    }

    fun navigateNext() {
        val list = _mediaList.value
        val current = _currentIndex.value
        if (current < list.size - 1) {
            _currentIndex.value = current + 1
        }
    }

    fun navigatePrev() {
        val current = _currentIndex.value
        if (current > 0) {
            _currentIndex.value = current - 1
        }
    }

    fun setCurrentIndex(index: Int) {
        _currentIndex.value = index
    }

    fun toggleImmersiveMode() {
        _isImmersiveMode.value = !_isImmersiveMode.value
    }

    fun getCurrentMedia(): Media? {
        val list = _mediaList.value
        val index = _currentIndex.value
        return list.getOrNull(index)
    }
}
