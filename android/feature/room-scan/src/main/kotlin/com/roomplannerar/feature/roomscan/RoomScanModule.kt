package com.roomplannerar.feature.roomscan

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal object RoomScanModule {
    @Provides
    fun deviceLengths(
        @ApplicationContext context: Context,
    ): DeviceLengthsReader = DeviceLengthsReader { context.deviceLengths() }
}
