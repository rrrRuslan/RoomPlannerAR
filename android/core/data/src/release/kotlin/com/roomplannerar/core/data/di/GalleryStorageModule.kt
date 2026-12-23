package com.roomplannerar.core.data.di

import com.roomplannerar.core.data.repository.GalleryRepository
import com.roomplannerar.core.data.repository.LocalGalleryRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface GalleryStorageModule {
    @Binds
    fun bindGalleryRepository(impl: LocalGalleryRepository): GalleryRepository
}
