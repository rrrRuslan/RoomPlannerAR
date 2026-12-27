package com.roomplannerar.core.data.catalog

import android.content.Context
import com.roomplannerar.core.data.launch.LaunchData
import com.roomplannerar.core.data.launch.LaunchDataLoader
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object CatalogModule {
    @Provides
    fun provideLaunchData(loader: LaunchDataLoader): LaunchData = loader

    @Provides
    @Singleton
    fun provideRoomSelection(
        @ApplicationContext context: Context,
    ): RoomSelectionStore = FileRoomSelectionStore(File(context.noBackupFilesDir, "catalog/selected-room"))
}
