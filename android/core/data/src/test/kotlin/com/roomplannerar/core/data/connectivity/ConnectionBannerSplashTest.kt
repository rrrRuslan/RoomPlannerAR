package com.roomplannerar.core.data.connectivity

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Splash hook: `ConnectionBannerController.setSuppressed` (spec: banners wait for the launch splash). */
class ConnectionBannerSplashTest {
    private fun TestScope.controller(monitor: FakeMonitor) =
        ConnectionBannerController(
            monitor,
            FakeForeground(),
            CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)),
        )

    @Test
    fun connectivity_connectionBannersWaitForTheLaunchSplash_offlineSplashLongerThanTwoSeconds() =
        runTest {
            val c = controller(FakeMonitor(online = false))
            c.setSuppressed(true) // splash starts
            advanceTimeBy(6_000)
            assertEquals(ConnectionBanner.None, c.banner.value) // no banner during the splash
            c.setSuppressed(false) // splash ends
            assertEquals(ConnectionBanner.Lost, c.banner.value) // shown at once
        }

    @Test
    fun connectivity_connectionBannersWaitForTheLaunchSplash_splashEndsBeforeTwoSecondsOffline() =
        runTest {
            val c = controller(FakeMonitor(online = false))
            c.setSuppressed(true)
            advanceTimeBy(500)
            c.setSuppressed(false) // e.g. skipped by tap
            assertEquals(ConnectionBanner.None, c.banner.value)
            advanceTimeBy(1_501)
            assertEquals(ConnectionBanner.Lost, c.banner.value) // 2 s after the loss
        }

    @Test
    fun connectivity_connectionBannersWaitForTheLaunchSplash_connectionReturnsDuringTheSplash() =
        runTest {
            val monitor = FakeMonitor(online = false)
            val c = controller(monitor)
            c.setSuppressed(true)
            advanceTimeBy(3_000)
            monitor.state.value = true // restored before the splash ends
            advanceTimeBy(1_000)
            c.setSuppressed(false)
            advanceTimeBy(10_000)
            assertEquals(ConnectionBanner.None, c.banner.value) // neither Lost nor Restored
        }
}
