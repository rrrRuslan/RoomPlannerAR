package com.roomplannerar.feature.arentry

import android.content.Context
import com.roomplannerar.core.data.flags.FileFlag
import com.roomplannerar.core.data.flags.LocalFlag
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Qualifier

/** The camera was denied and no grant has been seen since. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class CameraDenied

/** The last request ended without the access and without a rationale. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class CameraRefused

/** "Got it" on the lower-accuracy warning: once per installation. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class LowerAccuracyAcknowledged

@Module
@InstallIn(SingletonComponent::class)
internal object ArEntryModule {
    @Provides
    @LowerAccuracyAcknowledged
    fun lowerAccuracyAcknowledged(
        @ApplicationContext context: Context,
    ): LocalFlag = FileFlag(File(context.noBackupFilesDir, "ar-entry/lower-accuracy-acknowledged"))

    @Provides
    @CameraRefused
    fun cameraRefused(
        @ApplicationContext context: Context,
    ): LocalFlag = FileFlag(File(context.noBackupFilesDir, "ar-entry/camera-refused"))

    @Provides
    @CameraDenied
    fun cameraDenied(
        @ApplicationContext context: Context,
    ): LocalFlag = FileFlag(File(context.noBackupFilesDir, "ar-entry/camera-denied"))
}
