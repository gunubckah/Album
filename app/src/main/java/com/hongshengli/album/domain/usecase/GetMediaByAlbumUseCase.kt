package com.hongshengli.album.domain.usecase

import com.hongshengli.album.domain.model.Media
import com.hongshengli.album.domain.model.MediaType
import com.hongshengli.album.domain.repository.MediaRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetMediaByAlbumUseCase @Inject constructor(
    private val mediaRepository: MediaRepository
) {
    operator fun invoke(bucketId: Long, type: MediaType = MediaType.ALL): Flow<List<Media>> {
        return mediaRepository.getMediaByAlbum(bucketId, type)
    }
}
