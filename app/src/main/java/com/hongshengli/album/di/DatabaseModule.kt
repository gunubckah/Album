package com.hongshengli.album.di

import android.content.Context
import androidx.room.Room
import com.hongshengli.album.data.source.local.room.AlbumDatabase
import com.hongshengli.album.data.source.local.room.dao.FavoriteDao
import com.hongshengli.album.data.source.local.room.dao.TrashDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AlbumDatabase {
        return Room.databaseBuilder(
            context,
            AlbumDatabase::class.java,
            "album_database"
        ).build()
    }

    @Provides
    fun provideFavoriteDao(database: AlbumDatabase): FavoriteDao {
        return database.favoriteDao()
    }

    @Provides
    fun provideTrashDao(database: AlbumDatabase): TrashDao {
        return database.trashDao()
    }
}
