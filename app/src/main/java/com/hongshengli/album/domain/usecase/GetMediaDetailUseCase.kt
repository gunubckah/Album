package com.hongshengli.album.domain.usecase

import com.hongshengli.album.domain.model.Media
import com.hongshengli.album.domain.repository.MediaRepository
import javax.inject.Inject

class GetMediaDetailUseCase @Inject constructor(
    private val mediaRepository: MediaRepository
) {
    suspend operator fun invoke(id: Long): Media? {
        return mediaRepository.getMediaDetail(id)
    }
}
