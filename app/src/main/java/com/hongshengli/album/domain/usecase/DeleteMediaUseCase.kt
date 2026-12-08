package com.hongshengli.album.domain.usecase

import com.hongshengli.album.domain.model.Media
import com.hongshengli.album.domain.repository.MediaRepository
import javax.inject.Inject

class DeleteMediaUseCase @Inject constructor(
    private val mediaRepository: MediaRepository
) {
    suspend operator fun invoke(ids: List<Long>): Result<Unit> {
        return mediaRepository.deleteMedia(ids)
    }

    suspend operator fun invoke(media: Media): Result<Unit> {
        return mediaRepository.deleteMediaByUri(media.uri)
    }
}
