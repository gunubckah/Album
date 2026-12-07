package com.hongshengli.album.domain.usecase

import com.hongshengli.album.domain.repository.MediaRepository
import javax.inject.Inject

class MoveToTrashUseCase @Inject constructor(
    private val mediaRepository: MediaRepository
) {
    suspend operator fun invoke(ids: List<Long>): Result<Unit> {
        return mediaRepository.moveToTrash(ids)
    }
}
