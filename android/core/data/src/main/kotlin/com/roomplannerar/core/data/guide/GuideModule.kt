package com.roomplannerar.core.data.guide

import android.content.Context
import com.roomplannerar.core.data.connectivity.ApplicationScope
import com.roomplannerar.core.data.connectivity.ConnectivityMonitor
import com.roomplannerar.core.data.connectivity.ReconnectRetryCoordinator
import com.roomplannerar.core.data.images.PictureLimits
import com.roomplannerar.core.data.images.PictureStore
import com.roomplannerar.core.data.launch.IoDispatcher
import com.roomplannerar.core.network.asset.AssetFetcher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import java.io.File
import javax.inject.Qualifier
import javax.inject.Singleton

/** The stored icons of the guide topics. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class GuideIcons

@Module
@InstallIn(SingletonComponent::class)
object GuideModule {
    private val IconLimits =
        PictureLimits(maxFileBytes = 512 * 1024, maxTotalBytes = 4L * 1024 * 1024, imageTypeOnly = true)

    /** `noBackupFilesDir`: the menu has its icons offline, so the system must not clear them like a cache. */
    @Provides
    @Singleton
    @GuideIcons
    @Suppress("LongParameterList")
    fun provideIcons(
        @ApplicationContext context: Context,
        fetcher: AssetFetcher,
        connectivity: ConnectivityMonitor,
        retries: ReconnectRetryCoordinator,
        @ApplicationScope scope: CoroutineScope,
        @IoDispatcher io: CoroutineDispatcher,
    ): PictureStore =
        PictureStore(
            File(context.noBackupFilesDir, "guide-icons"),
            fetcher,
            connectivity,
            retries,
            scope,
            io,
            limits = IconLimits,
        )
}
