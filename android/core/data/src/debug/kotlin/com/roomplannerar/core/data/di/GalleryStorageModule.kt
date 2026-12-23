package com.roomplannerar.core.data.di

import android.content.Context
import com.roomplannerar.core.data.repository.DemoGalleryRepository
import com.roomplannerar.core.data.repository.GalleryRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.time.Clock
import javax.inject.Singleton

/** Debug builds show demo data; the release variant of this module binds the real storage. */
@Module
@InstallIn(SingletonComponent::class)
object GalleryStorageModule {
    @Provides
    @Singleton
    fun provideGalleryRepository(
        @ApplicationContext context: Context,
    ): GalleryRepository = DemoGalleryRepository(Clock.systemDefaultZone(), File(context.cacheDir, "demo-previews"))
}
