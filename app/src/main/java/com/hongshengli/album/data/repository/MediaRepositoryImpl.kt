package com.hongshengli.album.data.repository

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.hongshengli.album.data.source.local.mediastore.MediaStoreDataSource
import com.hongshengli.album.data.source.local.room.dao.TrashDao
import com.hongshengli.album.data.source.local.room.entity.TrashEntity
import com.hongshengli.album.domain.model.Media
import com.hongshengli.album.domain.model.MediaType
import com.hongshengli.album.domain.repository.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaRepositoryImpl @Inject constructor(
    private val mediaStoreDataSource: MediaStoreDataSource,
    private val contentResolver: ContentResolver,
    private val trashDao: TrashDao
) : MediaRepository {

    override fun getMediaStream(type: MediaType): Flow<List<Media>> {
        return mediaStoreDataSource.observeMedia(type)
    }

    override fun getMediaByAlbum(bucketId: Long, type: MediaType): Flow<List<Media>> = flow {
        emit(mediaStoreDataSource.queryMediaByBucket(bucketId, type))
    }.flowOn(Dispatchers.IO)

    override suspend fun deleteMedia(ids: List<Long>): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            for (id in ids) {
                val imageUri = ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id
                )
                val videoUri = ContentUris.withAppendedId(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id
                )

                try {
                    contentResolver.delete(imageUri, null, null)
                } catch (e: Exception) {
                    try {
                        contentResolver.delete(videoUri, null, null)
                    } catch (e2: Exception) {
                        // Could not delete
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteMediaByUri(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val deleted = contentResolver.delete(uri, null, null)
            if (deleted > 0) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("没有删除任何文件"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun moveToTrash(ids: List<Long>): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Android 11+: use system trash
                val uris = ids.map { id ->
                    ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                }
                // System will handle via createTrashRequest in Activity
            } else {
                // Pre-Android 11: soft delete via Room
                val now = System.currentTimeMillis()
                val expireAt = now + 30L * 24 * 60 * 60 * 1000 // 30 days
                val entities = ids.map { id ->
                    TrashEntity(
                        mediaId = id,
                        mediaUri = ContentUris.withAppendedId(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id
                        ).toString(),
                        displayName = "",
                        mimeType = "",
                        deletedAt = now,
                        expireAt = expireAt
                    )
                }
                trashDao.insertAll(entities)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun restoreFromTrash(ids: List<Long>): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            trashDao.deleteByMediaIds(ids)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun searchMedia(query: String): Flow<List<Media>> = flow {
        if (query.isBlank()) {
            emit(mediaStoreDataSource.queryMedia(MediaType.ALL))
        } else {
            emit(mediaStoreDataSource.searchByName(query))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun getMediaDetail(id: Long): Media? = withContext(Dispatchers.IO) {
        val allMedia = mediaStoreDataSource.queryMedia(MediaType.ALL)
        allMedia.find { it.id == id }
    }
}
