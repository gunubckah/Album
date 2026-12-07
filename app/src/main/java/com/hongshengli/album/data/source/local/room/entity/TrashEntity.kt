package com.hongshengli.album.data.source.local.room.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trash")
data class TrashEntity(
    @PrimaryKey
    val mediaId: Long,
    val mediaUri: String,
    val displayName: String,
    val mimeType: String,
    val deletedAt: Long,
    val expireAt: Long
)
