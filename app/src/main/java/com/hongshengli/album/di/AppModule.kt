package com.hongshengli.album.di

import android.content.ContentResolver
import android.content.Context
import com.hongshengli.album.data.source.local.datastore.SettingsDataSource
import com.hongshengli.album.data.source.local.mediastore.MediaStoreDataSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideContentResolver(@ApplicationContext context: Context): ContentResolver {
        return context.contentResolver
    }

    @Provides
    @Singleton
    fun provideMediaStoreDataSource(contentResolver: ContentResolver): MediaStoreDataSource {
        return MediaStoreDataSource(contentResolver)
    }

    @Provides
    @Singleton
    fun provideSettingsDataSource(@ApplicationContext context: Context): SettingsDataSource {
        return SettingsDataSource(context)
    }
}
