package com.hongshengli.album.domain.usecase

import com.hongshengli.album.domain.model.Album
import com.hongshengli.album.domain.repository.AlbumRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetAlbumsUseCase @Inject constructor(
    private val albumRepository: AlbumRepository
) {
    operator fun invoke(): Flow<List<Album>> = albumRepository.getAlbums()

    fun sortedByCount(): Flow<List<Album>> = albumRepository.getAlbumsSortedByCount()

    fun sortedByDate(): Flow<List<Album>> = albumRepository.getAlbumsSortedByDate()
}
