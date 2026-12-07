package com.hongshengli.album.data.repository

import android.content.ContentResolver
import android.provider.MediaStore
import com.hongshengli.album.domain.model.Album
import com.hongshengli.album.domain.repository.AlbumRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlbumRepositoryImpl @Inject constructor(
    private val contentResolver: ContentResolver
) : AlbumRepository {

    override fun getAlbums(): Flow<List<Album>> = flow {
        emit(queryAlbums())
    }.flowOn(Dispatchers.IO)

    override fun getAlbumsSortedByCount(): Flow<List<Album>> =
        getAlbums().map { albums -> albums.sortedByDescending { it.mediaCount } }

    override fun getAlbumsSortedByDate(): Flow<List<Album>> =
        getAlbums().map { albums -> albums.sortedByDescending { it.lastModified } }

    private fun queryAlbums(): List<Album> {
        val albumMap = mutableMapOf<Long, AlbumData>()

        // Query image albums
        queryImageAlbums(albumMap)
        // Query video albums
        queryVideoAlbums(albumMap)

        val albums = albumMap.values.map { data ->
            Album(
                id = data.bucketId,
                name = data.bucketName,
                coverUri = data.coverUri,
                mediaCount = data.count,
                lastModified = data.lastModified
            )
        }.sortedByDescending { it.lastModified }

        // “所有照片”不是真实 Bucket，作为虚拟相册固定放在列表首位。
        // bucketId = -1 会被 MediaGridViewModel 识别为“查询全部媒体”。
        val allPhotos = Album(
            id = Album.ALL_PHOTOS_ID,
            name = Album.ALL_PHOTOS_NAME,
            coverUri = albums.filter { it.coverUri != null }
                .maxByOrNull { it.lastModified }
                ?.coverUri,
            mediaCount = albums.sumOf { it.mediaCount },
            lastModified = albums.maxOfOrNull { it.lastModified } ?: 0L
        )

        return listOf(allPhotos) + albums
    }

    private fun queryImageAlbums(albumMap: MutableMap<Long, AlbumData>) {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED
        )

        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection, null, null, sortOrder
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val bucketIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
            val bucketNameColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val dateAddedColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val bucketId = cursor.getLong(bucketIdColumn)
                val bucketName = cursor.getString(bucketNameColumn) ?: "Unknown"
                val dateAdded = cursor.getLong(dateAddedColumn)

                val uri = android.content.ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id
                )

                val existing = albumMap[bucketId]
                if (existing == null) {
                    albumMap[bucketId] = AlbumData(
                        bucketId = bucketId,
                        bucketName = bucketName,
                        coverUri = uri,
                        count = 1,
                        lastModified = dateAdded
                    )
                } else {
                    albumMap[bucketId] = existing.copy(
                        count = existing.count + 1,
                        lastModified = maxOf(existing.lastModified, dateAdded)
                    )
                }
            }
        }
    }

    private fun queryVideoAlbums(albumMap: MutableMap<Long, AlbumData>) {
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.BUCKET_ID,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DATE_ADDED
        )

        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

        contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection, null, null, sortOrder
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val bucketIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
            val bucketNameColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val dateAddedColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val bucketId = cursor.getLong(bucketIdColumn)
                val bucketName = cursor.getString(bucketNameColumn) ?: "Unknown"
                val dateAdded = cursor.getLong(dateAddedColumn)

                val uri = android.content.ContentUris.withAppendedId(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id
                )

                val existing = albumMap[bucketId]
                if (existing == null) {
                    albumMap[bucketId] = AlbumData(
                        bucketId = bucketId,
                        bucketName = bucketName,
                        coverUri = uri,
                        count = 1,
                        lastModified = dateAdded
                    )
                } else {
                    albumMap[bucketId] = existing.copy(
                        count = existing.count + 1,
                        lastModified = maxOf(existing.lastModified, dateAdded),
                        coverUri = existing.coverUri ?: uri
                    )
                }
            }
        }
    }

    private data class AlbumData(
        val bucketId: Long,
        val bucketName: String,
        val coverUri: android.net.Uri?,
        val count: Int,
        val lastModified: Long
    )
}
