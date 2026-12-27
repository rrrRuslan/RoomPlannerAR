package com.roomplannerar.core.data.catalog

import android.content.Context
import android.util.Log
import com.roomplannerar.core.data.connectivity.ApplicationScope
import com.roomplannerar.core.data.connectivity.ConnectivityMonitor
import com.roomplannerar.core.data.connectivity.ReconnectRetryCoordinator
import com.roomplannerar.core.data.launch.IoDispatcher
import com.roomplannerar.core.network.asset.AssetFetcher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Singleton

/** The files of the catalog: model downloads and pictures. */
@Module
@InstallIn(SingletonComponent::class)
object CatalogFilesModule {
    @Provides
    @Singleton
    fun provideAssetFetcher(
        client: OkHttpClient,
        @IoDispatcher io: CoroutineDispatcher,
    ): AssetFetcher = AssetFetcher(client, io)

    /** `noBackupFilesDir`: not in backups or device transfer, and not cleared by the system like a cache. */
    @Provides
    @Singleton
    fun provideModelFiles(
        @ApplicationContext context: Context,
    ): ModelFileStore = ModelFileStore(File(context.noBackupFilesDir, "catalog-models"))

    /** TEMPORARY: KAN-72 replaces the header check with the 3D check of `core:ar`. */
    @Provides
    fun provideInspector(inspector: GlbHeaderInspector): ModelFileInspector = inspector

    @Provides
    fun provideTransfer(
        fetcher: AssetFetcher,
        store: ModelFileStore,
        inspector: ModelFileInspector,
    ): ModelTransfer = ModelTransfer(fetcher, store, inspector)

    @Provides
    fun provideDiagnostics(): CatalogDiagnostics = CatalogDiagnostics { Log.w("Catalog", it) }

    @Provides
    @Singleton
    @Suppress("LongParameterList")
    fun provideImages(
        @ApplicationContext context: Context,
        fetcher: AssetFetcher,
        connectivity: ConnectivityMonitor,
        retries: ReconnectRetryCoordinator,
        catalog: CatalogRepository,
        @ApplicationScope scope: CoroutineScope,
        @IoDispatcher io: CoroutineDispatcher,
    ): CatalogImages =
        CatalogImages(
            File(context.noBackupFilesDir, "catalog-images"),
            fetcher,
            connectivity,
            retries,
            catalog.picturesInUse,
            scope,
            io,
        )
}
