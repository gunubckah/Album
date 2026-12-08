package com.hongshengli.album.domain.repository

import android.net.Uri
import com.hongshengli.album.domain.model.Media
import com.hongshengli.album.domain.model.MediaType
import kotlinx.coroutines.flow.Flow

interface MediaRepository {
    fun getMediaStream(type: MediaType): Flow<List<Media>>
    fun getMediaByAlbum(bucketId: Long, type: MediaType): Flow<List<Media>>
    suspend fun deleteMedia(ids: List<Long>): Result<Unit>
    suspend fun deleteMediaByUri(uri: Uri): Result<Unit>
    suspend fun moveToTrash(ids: List<Long>): Result<Unit>
    suspend fun restoreFromTrash(ids: List<Long>): Result<Unit>
    fun searchMedia(query: String): Flow<List<Media>>
    suspend fun getMediaDetail(id: Long): Media?
}
