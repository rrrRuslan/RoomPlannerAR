package com.roomplannerar.nativeapp

import android.app.Application
import com.roomplannerar.core.data.connectivity.ConnectionBannerController
import com.roomplannerar.core.data.connectivity.ProcessForegroundTracker
import com.roomplannerar.core.data.connectivity.ReconnectRetryCoordinator
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class RoomPlannerApplication : Application() {
    @Inject lateinit var foregroundTracker: ProcessForegroundTracker

    // Injected only to create the app-wide singletons at process start, so they observe the connection from launch.
    @Inject lateinit var bannerController: ConnectionBannerController

    @Inject lateinit var reconnectRetry: ReconnectRetryCoordinator

    override fun onCreate() {
        super.onCreate()
        foregroundTracker.start()
    }
}
