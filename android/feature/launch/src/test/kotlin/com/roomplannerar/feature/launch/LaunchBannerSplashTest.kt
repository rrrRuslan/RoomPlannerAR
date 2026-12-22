package com.roomplannerar.feature.launch

import com.roomplannerar.core.data.connectivity.AppForegroundState
import com.roomplannerar.core.data.connectivity.ConnectionBanner
import com.roomplannerar.core.data.connectivity.ConnectionBannerController
import com.roomplannerar.core.data.connectivity.ConnectivityMonitor
import com.roomplannerar.core.data.connectivity.ManualRetryPolicy
import com.roomplannerar.core.data.launch.FirstLaunchStore
import com.roomplannerar.core.data.launch.InstalledVersion
import com.roomplannerar.core.data.launch.LaterRecord
import com.roomplannerar.core.data.launch.LaunchClock
import com.roomplannerar.core.data.launch.LaunchDataLoader
import com.roomplannerar.core.data.launch.LaunchSession
import com.roomplannerar.core.data.launch.UpdateLaterStore
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The real splash view model wired to the real banner controller (add-connectivity, "Connection banners wait for the
 * launch splash"): the ViewModel hides the banner while the splash is shown.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LaunchBannerSplashTest {
    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.rig(online: Boolean): Rig {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return Rig(testScheduler, online).also { runCurrent() }
    }

    @Test
    fun connectivity_connectionBannersWaitForTheLaunchSplash_offlineSplashLongerThanTwoSeconds() =
        runTest {
            val rig = rig(online = false)
            advanceTimeBy(5_000)
            assertEquals(ConnectionBanner.None, rig.controller.banner.value) // no banner during the splash
            rig.viewModel.onAction(LaunchAction.SplashFinished(fullyPlayed = true))
            runCurrent()
            assertEquals(ConnectionBanner.Lost, rig.controller.banner.value) // right after the splash
        }

    @Test
    fun connectivity_connectionBannersWaitForTheLaunchSplash_splashEndsBeforeTwoSecondsOffline() =
        runTest {
            val rig = rig(online = false)
            advanceTimeBy(1_000)
            rig.viewModel.onAction(LaunchAction.SplashFinished(fullyPlayed = true))
            runCurrent()
            assertEquals(ConnectionBanner.None, rig.controller.banner.value)
            advanceTimeBy(1_100) // 2 s since the connection was lost
            assertEquals(ConnectionBanner.Lost, rig.controller.banner.value)
        }

    @Test
    fun connectivity_connectionBannersWaitForTheLaunchSplash_connectionReturnsDuringTheSplash() =
        runTest {
            val rig = rig(online = false)
            advanceTimeBy(3_000)
            rig.online.value = true
            advanceTimeBy(1_000)
            rig.viewModel.onAction(LaunchAction.SplashFinished(fullyPlayed = true))
            advanceTimeBy(5_000)
            assertEquals(ConnectionBanner.None, rig.controller.banner.value) // neither "lost" nor "restored"
        }
}

/** The real launch view model and banner controller on a shared virtual clock. */
internal class Rig(
    scheduler: TestCoroutineScheduler,
    online: Boolean,
) {
    val online = MutableStateFlow(online)
    private val dispatcher = StandardTestDispatcher(scheduler)
    val controller =
        ConnectionBannerController(
            object : ConnectivityMonitor {
                override val isOnline: StateFlow<Boolean> = this@Rig.online

                override fun refresh() = Unit
            },
            object : AppForegroundState {
                override val isForeground: StateFlow<Boolean> = MutableStateFlow(true)
            },
            CoroutineScope(SupervisorJob() + dispatcher),
        )
    private val loader =
        mockk<LaunchDataLoader>(relaxed = true) {
            every { attemptActive } returns MutableStateFlow(true)
            every { snapshot } returns MutableStateFlow(null)
        }
    val viewModel =
        LaunchViewModel(
            loader,
            LaunchSession(),
            object : FirstLaunchStore {
                override fun isDone() = true

                override fun markDone() = Unit
            },
            object : UpdateLaterStore {
                override fun read(): LaterRecord? = null

                override fun write(record: LaterRecord) = Unit
            },
            object : InstalledVersion {
                override val version = null
            },
            { com.roomplannerar.core.data.launch.PostLaunchTarget.Home },
            mockk<ManualRetryPolicy>(),
            controller,
            { false },
            object : LaunchClock {
                override fun nanoTime() = 0L

                override fun currentTimeMillis() = 0L
            },
            dispatcher,
        )
}
