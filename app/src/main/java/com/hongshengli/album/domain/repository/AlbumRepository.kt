package com.hongshengli.album.domain.repository

import com.hongshengli.album.domain.model.Album
import kotlinx.coroutines.flow.Flow

interface AlbumRepository {
    fun getAlbums(): Flow<List<Album>>
    fun getAlbumsSortedByCount(): Flow<List<Album>>
    fun getAlbumsSortedByDate(): Flow<List<Album>>
}
