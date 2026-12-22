package com.roomplannerar.core.data.connectivity

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

/** Process-wide scope for app-level observers (connection state, banners, retries). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
object ConnectivityModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun provideConnectivityMonitor(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
    ): ConnectivityMonitor = DefaultConnectivityMonitor(AndroidNetworkSource(context), scope)
}

@Module
@InstallIn(SingletonComponent::class)
interface ForegroundModule {
    @Binds
    fun bindForeground(impl: ProcessForegroundTracker): AppForegroundState
}
