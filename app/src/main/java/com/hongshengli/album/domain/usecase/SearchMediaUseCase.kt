package com.hongshengli.album.domain.usecase

import com.hongshengli.album.domain.model.Media
import com.hongshengli.album.domain.repository.MediaRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class SearchMediaUseCase @Inject constructor(
    private val mediaRepository: MediaRepository
) {
    operator fun invoke(query: String): Flow<List<Media>> {
        return mediaRepository.searchMedia(query)
    }
}
