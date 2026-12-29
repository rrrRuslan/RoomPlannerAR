package com.roomplannerar.nativeapp

import android.app.Application
import com.roomplannerar.core.data.connectivity.ConnectionBannerController
import com.roomplannerar.core.data.connectivity.ProcessForegroundTracker
import com.roomplannerar.core.data.connectivity.ReconnectRetryCoordinator
import com.roomplannerar.core.data.consent.ConsentRepository
import com.roomplannerar.core.data.launch.LaunchDataLoader
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class RoomPlannerApplication : Application() {
    @Inject lateinit var foregroundTracker: ProcessForegroundTracker

    // Injected only to create the app-wide singletons at process start, so they observe the connection from launch.
    @Inject lateinit var bannerController: ConnectionBannerController

    @Inject lateinit var reconnectRetry: ReconnectRetryCoordinator

    @Inject lateinit var launchData: LaunchDataLoader

    @Inject lateinit var consent: ConsentRepository

    override fun onCreate() {
        super.onCreate()
        // Before anything else: collection follows the saved consent (ADR-013).
        consent.onProcessStart()
        foregroundTracker.start()
        // Cold start: loading of the launch data begins at once, parallel to the splash (app-launch).
        launchData.start()
    }
}
