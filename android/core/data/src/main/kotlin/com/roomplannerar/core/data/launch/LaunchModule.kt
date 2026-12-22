package com.roomplannerar.core.data.launch

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.roomplannerar.core.network.ApiOrigin
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.io.File
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Module
@InstallIn(SingletonComponent::class)
object LaunchModule {
    private const val DIRECTORY = "launch-data"

    @Provides
    @IoDispatcher
    fun provideIo(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    fun provideCache(
        @ApplicationContext context: Context,
        origin: ApiOrigin,
    ): LaunchCacheStore = FileLaunchCacheStore(File(context.filesDir, "$DIRECTORY/cache"), origin.value)

    @Provides
    @Singleton
    fun provideLaterStore(
        @ApplicationContext context: Context,
    ): UpdateLaterStore = FileUpdateLaterStore(File(context.filesDir, "$DIRECTORY/later"))

    @Provides
    @Singleton
    fun provideFirstLaunchStore(
        @ApplicationContext context: Context,
    ): FirstLaunchStore = FileFirstLaunchStore(File(context.filesDir, "$DIRECTORY/first-launch-done"))

    @Provides
    @Singleton
    fun provideClock(): LaunchClock =
        object : LaunchClock {
            override fun nanoTime() = android.os.SystemClock.elapsedRealtimeNanos()

            override fun currentTimeMillis() = System.currentTimeMillis()
        }

    @Provides
    @Singleton
    fun provideDiagnostics(): LaunchDiagnostics = LaunchDiagnostics { Log.d("LaunchData", it) }

    @Provides
    @Singleton
    fun provideInstalledVersion(
        @ApplicationContext context: Context,
    ): InstalledVersion =
        object : InstalledVersion {
            override val version: AppVersion? =
                try {
                    AppVersion.parse(context.packageManager.getPackageInfo(context.packageName, 0).versionName)
                } catch (
                    @Suppress("SwallowedException") failure: PackageManager.NameNotFoundException,
                ) {
                    null
                }
        }

    /** Until onboarding exists (task 4.6) every launch goes home. */
    @Provides
    fun providePostLaunchRouter(): PostLaunchRouter = PostLaunchRouter { PostLaunchTarget.Home }
}
