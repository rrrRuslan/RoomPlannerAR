package com.roomplannerar.core.ar.di

import android.content.Context
import com.roomplannerar.core.ar.capability.ArCoreCapabilityChecker
import com.roomplannerar.core.ar.capability.ArCoreServicesInstaller
import com.roomplannerar.core.ar.capability.ArServicesInstaller
import com.roomplannerar.core.ar.capability.DeviceCapabilityChecker
import com.roomplannerar.core.ar.modelfile.GlbFileChecker
import com.roomplannerar.core.ar.modelfile.ModelFileChecker
import com.roomplannerar.core.ar.scan.RoomScanFactory
import com.roomplannerar.core.ar.scan.RoomScanModel
import com.roomplannerar.core.ar.session.ArSessionFactory
import com.roomplannerar.core.ar.session.ArSessionModel
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal object ArModule {
    @Provides
    fun deviceCapabilityChecker(
        @ApplicationContext context: Context,
    ): DeviceCapabilityChecker = ArCoreCapabilityChecker(context)

    @Provides
    fun arServicesInstaller(
        @ApplicationContext context: Context,
    ): ArServicesInstaller = ArCoreServicesInstaller(context)

    @Provides
    fun arSessionFactory(): ArSessionFactory = ArSessionFactory(::ArSessionModel)

    @Provides
    fun roomScanFactory(): RoomScanFactory = RoomScanFactory { RoomScanModel(it) }

    @Provides
    fun modelFileChecker(): ModelFileChecker = GlbFileChecker()
}
