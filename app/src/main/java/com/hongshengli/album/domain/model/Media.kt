package com.hongshengli.album.domain.model

import android.net.Uri

data class Media(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val mediaType: MediaType,
    val bucketId: Long,
    val bucketName: String,
    val size: Long,
    val width: Int,
    val height: Int,
    val duration: Long = 0L,
    val dateAdded: Long,
    val dateModified: Long,
    val dateTaken: Long = 0L,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isFavorite: Boolean = false,
    val isTrashed: Boolean = false
)
