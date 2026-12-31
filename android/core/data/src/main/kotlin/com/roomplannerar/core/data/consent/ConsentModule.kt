package com.roomplannerar.core.data.consent

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ConsentModule {
    @Provides
    @Singleton
    fun provideConsentStore(
        @ApplicationContext context: Context,
    ): ConsentStore = FileConsentStore(consentFile(context))

    /** PR 2 of KAN-101 binds the Firebase wrapper here. */
    @Provides
    @Singleton
    fun provideDataCollection(): DataCollection = NoDataCollection

    internal fun consentFile(context: Context) = File(context.noBackupFilesDir, "consent/decision")
}
