package com.roomplannerar.core.data.onboarding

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
import javax.inject.Singleton

/** Set only by "Continue" on the usage tips. An unreadable mark reads as unset: onboarding is shown. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class OnboardingCompleted

@Module
@InstallIn(SingletonComponent::class)
object OnboardingModule {
    /** Of this installation: an update keeps it, a reinstall or a new device does not. */
    @Provides
    @Singleton
    @OnboardingCompleted
    fun provideOnboardingCompleted(
        @ApplicationContext context: Context,
    ): LocalFlag = FileFlag(File(context.noBackupFilesDir, "onboarding/completed"))
}
