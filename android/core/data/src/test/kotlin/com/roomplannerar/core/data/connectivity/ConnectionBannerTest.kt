package com.roomplannerar.core.data.connectivity

import app.cash.turbine.test
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectionBannerTest {
    private val online = MutableStateFlow(true)
    private val enabled = MutableStateFlow(true)

    @Test
    fun connectivity_ConnectionLostBanner_appearsAfterTwoSecondsWithoutConnection() =
        runTest {
            connectionBannerFlow(online, enabled).test {
                assertEquals(ConnectionBanner.None, awaitItem())
                online.value = false
                advanceTimeBy(1_999)
                expectNoEvents()
                advanceTimeBy(2)
                assertEquals(ConnectionBanner.Lost, awaitItem())
            }
        }

    @Test
    fun connectivity_ConnectionLostBanner_shortOutageShowsNothing() =
        runTest {
            connectionBannerFlow(online, enabled).test {
                assertEquals(ConnectionBanner.None, awaitItem())
                online.value = false
                advanceTimeBy(1_500)
                online.value = true
                advanceTimeBy(10_000)
                expectNoEvents()
            }
        }

    @Test
    fun connectivity_ConnectionLostBanner_launchWithoutConnectionShowsAfterTwoSeconds() =
        runTest {
            online.value = false
            connectionBannerFlow(online, enabled).test {
                assertEquals(ConnectionBanner.None, awaitItem())
                advanceTimeBy(2_001)
                assertEquals(ConnectionBanner.Lost, awaitItem())
            }
        }

    @Test
    fun connectivity_ConnectionLostBanner_repeatedLossEventsDoNotStackBanners() =
        runTest {
            val reports = MutableSharedFlow<Boolean>()
            connectionBannerFlow(reports, enabled).test {
                assertEquals(ConnectionBanner.None, awaitItem())
                reports.emit(false)
                advanceTimeBy(2_001)
                assertEquals(ConnectionBanner.Lost, awaitItem())
                reports.emit(false) // the system reports "no network" again
                advanceTimeBy(10_000)
                expectNoEvents() // still one banner, no flicker
            }
        }

    @Test
    fun connectivity_ConnectionRestoredBanner_replacesLostAndHidesAfterThreeSeconds() =
        runTest {
            connectionBannerFlow(online, enabled).test {
                awaitItem()
                online.value = false
                advanceTimeBy(2_001)
                assertEquals(ConnectionBanner.Lost, awaitItem())
                online.value = true
                assertEquals(ConnectionBanner.Restored, awaitItem())
                advanceTimeBy(2_999)
                expectNoEvents()
                advanceTimeBy(2)
                assertEquals(ConnectionBanner.None, awaitItem())
            }
        }

    @Test
    fun connectivity_ConnectionRestoredBanner_noRestoredBannerWithoutPreviousLoss() =
        runTest {
            connectionBannerFlow(online, enabled).test {
                assertEquals(ConnectionBanner.None, awaitItem())
                online.value = false
                advanceTimeBy(500)
                online.value = true
                advanceTimeBy(10_000)
                expectNoEvents()
            }
        }

    @Test
    fun connectivity_ConnectionRestoredBanner_lostAgainHidesRestoredAtOnceThenLostAfterTwoSeconds() =
        runTest {
            connectionBannerFlow(online, enabled).test {
                awaitItem()
                online.value = false
                advanceTimeBy(2_001)
                awaitItem() // Lost
                online.value = true
                assertEquals(ConnectionBanner.Restored, awaitItem())
                advanceTimeBy(1_000)
                online.value = false
                assertEquals(ConnectionBanner.None, awaitItem())
                advanceTimeBy(1_999)
                expectNoEvents()
                advanceTimeBy(2)
                assertEquals(ConnectionBanner.Lost, awaitItem())
            }
        }

    @Test
    fun connectivity_ConnectionRestoredBanner_restoredInBackgroundIsShownOnReturn() =
        runTest {
            connectionBannerFlow(online, enabled).test {
                awaitItem()
                online.value = false
                advanceTimeBy(2_001)
                assertEquals(ConnectionBanner.Lost, awaitItem())
                enabled.value = false // app goes to background
                assertEquals(ConnectionBanner.None, awaitItem())
                online.value = true
                advanceTimeBy(10_000)
                expectNoEvents() // nothing is shown, and the restored timer has not started
                enabled.value = true // back to foreground
                assertEquals(ConnectionBanner.Restored, awaitItem())
                advanceTimeBy(3_001)
                assertEquals(ConnectionBanner.None, awaitItem())
            }
        }

    @Test
    fun connectivity_ConnectionStateIsTracked_lossInBackgroundShowsBannerOnReturn() =
        runTest {
            connectionBannerFlow(online, enabled).test {
                awaitItem()
                enabled.value = false
                online.value = false
                advanceTimeBy(5_000)
                expectNoEvents()
                enabled.value = true
                assertEquals(ConnectionBanner.Lost, awaitItem())
            }
        }

    @Test
    fun connectivity_ConnectionLostBanner_suppressedWhileSplashThenShownRightAfter() =
        runTest {
            online.value = false
            enabled.value = false // splash: the controller suppresses the banner
            connectionBannerFlow(online, enabled).test {
                assertEquals(ConnectionBanner.None, awaitItem())
                advanceTimeBy(6_000)
                expectNoEvents()
                enabled.value = true
                assertEquals(ConnectionBanner.Lost, awaitItem())
            }
        }
}
