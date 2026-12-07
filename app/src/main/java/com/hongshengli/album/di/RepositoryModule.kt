package com.hongshengli.album.di

import com.hongshengli.album.data.repository.AlbumRepositoryImpl
import com.hongshengli.album.data.repository.MediaRepositoryImpl
import com.hongshengli.album.domain.repository.AlbumRepository
import com.hongshengli.album.domain.repository.MediaRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindMediaRepository(impl: MediaRepositoryImpl): MediaRepository

    @Binds
    @Singleton
    abstract fun bindAlbumRepository(impl: AlbumRepositoryImpl): AlbumRepository
}
