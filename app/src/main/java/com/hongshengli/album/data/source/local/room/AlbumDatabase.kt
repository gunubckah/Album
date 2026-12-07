package com.hongshengli.album.data.source.local.room

import androidx.room.Database
import androidx.room.RoomDatabase
import com.hongshengli.album.data.source.local.room.dao.FavoriteDao
import com.hongshengli.album.data.source.local.room.dao.TrashDao
import com.hongshengli.album.data.source.local.room.entity.FavoriteEntity
import com.hongshengli.album.data.source.local.room.entity.TrashEntity

@Database(
    entities = [FavoriteEntity::class, TrashEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AlbumDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun trashDao(): TrashDao
}
