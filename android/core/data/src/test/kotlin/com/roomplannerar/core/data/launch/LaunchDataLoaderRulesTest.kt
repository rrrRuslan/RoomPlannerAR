package com.roomplannerar.core.data.launch

import com.roomplannerar.core.data.connectivity.AppForegroundState
import com.roomplannerar.core.data.connectivity.ConnectivityMonitor
import com.roomplannerar.core.data.connectivity.ReconnectRetryCoordinator
import com.roomplannerar.core.network.launch.LaunchPart
import com.roomplannerar.core.network.launch.LaunchTransport
import com.roomplannerar.core.network.launch.TransportFailure
import com.roomplannerar.core.network.launch.TransportResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LaunchDataLoaderRulesTest {
    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_deadlinePassedInTheBackgroundEndsTheAttemptOnReturn() =
        runTest {
            val rig = LoaderRig(this)
            rig.cache.parts[LaunchPart.Menu] = CachedPart(validBody(LaunchPart.Menu), null)
            rig.cache.parts[LaunchPart.Models] = CachedPart(validBody(LaunchPart.Models), null)
            rig.transport.handler = { _, _ ->
                delay(60_000)
                TransportResult.NotModified
            }
            rig.loader.start()
            advanceTimeBy(2_000)
            rig.foreground.state.value = false
            rig.sleptMillis = 30_000 // the monotonic clock ran on, the scheduler (uptime) did not
            runCurrent()
            assertTrue(rig.loader.attemptActive.value) // nothing wakes the timer while the device sleeps
            rig.foreground.state.value = true
            runCurrent()
            assertFalse(rig.loader.attemptActive.value) // ended by the check on return, not by the timer
            assertTrue(testScheduler.currentTime < 10_000L)
            assertTrue(
                rig.loader.snapshot.value!!
                    .catalogAvailable,
            )
        }

    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_returnToTheForegroundBeforeTheDeadlineDoesNotEndTheAttempt() =
        runTest {
            val rig = LoaderRig(this)
            rig.transport.handler = { _, _ ->
                delay(5_000)
                TransportResult.Ok(validBody(LaunchPart.Guide), null)
            }
            rig.loader.start()
            advanceTimeBy(1_000)
            rig.foreground.state.value = false
            rig.sleptMillis = 1_000
            rig.foreground.state.value = true
            runCurrent()
            assertTrue(rig.loader.attemptActive.value)
        }

    @Test
    fun appLaunch_launchLoadingState_unexpectedFailureStillPublishesASnapshotWithTheServerReason() =
        runTest {
            val rig = LoaderRig(this)
            rig.cache.readFailure = IllegalStateException("broken cache")
            rig.loader.start()
            advanceUntilIdle()
            assertFalse(rig.loader.attemptActive.value)
            val snapshot = rig.loader.snapshot.value!!
            assertEquals(PartFailure.Server, snapshot.catalogFailure())
            assertTrue(LaunchPart.entries.all { snapshot.slots[it]!!.failure == PartFailure.Server })
        }

    @Test
    fun appLaunch_launchLoadingState_cancellationIsNotSwallowedAsAnUnexpectedFailure() =
        runTest {
            val rig = LoaderRig(this)
            rig.cache.readFailure = kotlinx.coroutines.CancellationException("cancelled")
            rig.loader.start()
            advanceUntilIdle()
            assertNull(rig.loader.snapshot.value)
            assertFalse(rig.loader.attemptActive.value)
        }

    @Test
    fun appLaunch_launchLoadingState_timeoutReasonIsTheStateAtTheDeadlineNotAnEarlierDrop() =
        runTest {
            val rig = LoaderRig(this)
            rig.transport.handler = { _, _ ->
                delay(60_000)
                TransportResult.NotModified
            }
            rig.loader.start()
            advanceTimeBy(3_000)
            rig.monitor.state.value = false
            advanceTimeBy(2_000)
            rig.monitor.state.value = true // back online well before the deadline
            advanceUntilIdle()
            assertEquals(
                PartFailure.Server,
                rig.loader.snapshot.value!!
                    .catalogFailure(),
            )
        }

    @Test
    fun appLaunch_launchOfflineStateWithoutCachedCatalog_catalogAppearsAfterContinueOnceTheConnectionReturns() =
        runTest {
            val rig = LoaderRig(this, online = false)
            rig.loader.start()
            advanceUntilIdle()
            assertEquals(
                PartFailure.Offline,
                rig.loader.snapshot.value!!
                    .catalogFailure(),
            )
            // The user has continued without the catalog; the launch is over.
            rig.monitor.state.value = true
            advanceUntilIdle()
            assertTrue(
                rig.loader.snapshot.value!!
                    .catalogAvailable,
            )
        }

    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_snapshotMapCannotBeChangedByTheLoader() =
        runTest {
            val rig = LoaderRig(this)
            rig.loader.start()
            advanceUntilIdle()
            val first = rig.loader.snapshot.value!!
            val before = first.slots.size
            rig.transport.handler = { _, _ -> rig.failure(500) }
            rig.loader.refresh()
            assertEquals(before, first.slots.size)
            assertTrue(first.slots.values.all { it.fresh }) // the old snapshot is a copy, not a live view
        }

    /** Menu fails with 500, guide fails because the connection is gone (it stays gone after the attempt). */
    private fun LoaderRig.menuServerErrorGuideOffline() {
        transport.handler = { part, _ ->
            when (part) {
                LaunchPart.Menu -> {
                    failure(500)
                }

                LaunchPart.Guide -> {
                    monitor.state.value = false
                    networkFailure
                }

                else -> {
                    TransportResult.Ok(validBody(part), null)
                }
            }
        }
    }

    @Test
    fun appLaunch_launchErrorStateWithoutCachedCatalog_noAutomaticRetryWhenOtherPartsFailedOffline() =
        runTest {
            val rig = LoaderRig(this)
            rig.menuServerErrorGuideOffline()
            rig.loader.start()
            advanceUntilIdle()
            val snapshot = rig.loader.snapshot.value!!
            assertTrue(snapshot.isServerErrorWithoutCatalog) // row 6: the error screen
            assertEquals(PartFailure.Offline, snapshot.slots[LaunchPart.Guide]!!.failure)
            val calls = rig.transport.calls.size
            rig.monitor.state.value = true // the connection is restored
            advanceUntilIdle()
            assertEquals(calls, rig.transport.calls.size) // no automatic attempt
        }

    @Test
    fun appLaunch_launchErrorStateWithoutCachedCatalog_noAutomaticRetryAfterContinueEither() =
        runTest {
            val rig = LoaderRig(this)
            rig.menuServerErrorGuideOffline()
            rig.loader.start()
            advanceUntilIdle()
            val calls = rig.transport.calls.size
            // The user continued without the catalog: the loader state does not change, the rule does not either.
            repeat(2) {
                rig.monitor.state.value = true
                advanceUntilIdle()
                rig.monitor.state.value = false
                advanceUntilIdle()
            }
            rig.monitor.state.value = true
            advanceUntilIdle()
            assertEquals(calls, rig.transport.calls.size)
        }

    @Test
    fun appLaunch_launchErrorStateWithoutCachedCatalog_manualRetryRecomputesTheRule() =
        runTest {
            val rig = LoaderRig(this)
            rig.menuServerErrorGuideOffline()
            rig.loader.start()
            advanceUntilIdle()
            // The manual attempt: the catalog parts load, only the guide is still offline.
            rig.transport.handler = { part, _ ->
                if (part == LaunchPart.Guide) {
                    rig.monitor.state.value = false
                    rig.networkFailure
                } else {
                    TransportResult.Ok(validBody(part), null)
                }
            }
            rig.monitor.state.value = true
            advanceUntilIdle()
            rig.loader.refresh()
            advanceUntilIdle()
            val snapshot = rig.loader.snapshot.value!!
            assertTrue(snapshot.catalogAvailable)
            assertFalse(snapshot.isServerErrorWithoutCatalog)
            val calls = rig.transport.calls.size
            rig.monitor.state.value = true // the rule now allows the retry: catalog is there, guide is offline
            advanceUntilIdle()
            assertTrue(rig.transport.calls.size > calls)
        }

    @Test
    fun appLaunch_launchOfflineStateWithoutCachedCatalog_automaticRetryWhenTheCachedCatalogHasAnOfflineGuide() =
        runTest {
            val rig = LoaderRig(this)
            rig.cache.parts[LaunchPart.Menu] = CachedPart(validBody(LaunchPart.Menu), null)
            rig.cache.parts[LaunchPart.Models] = CachedPart(validBody(LaunchPart.Models), null)
            rig.transport.handler = { part, _ ->
                if (part == LaunchPart.Guide && rig.transport.calls.count { it.first == part } == 1) {
                    rig.monitor.state.value = false
                    rig.networkFailure
                } else {
                    TransportResult.Ok(validBody(part), null)
                }
            }
            rig.loader.start()
            advanceUntilIdle()
            assertEquals(
                PartFailure.Offline,
                rig.loader.snapshot.value!!
                    .slots[LaunchPart.Guide]!!
                    .failure,
            )
            rig.monitor.state.value = true // the connection returns: the catalog exists, so the retry runs
            advanceUntilIdle()
            assertTrue(rig.transport.calls.count { it.first == LaunchPart.Guide } >= 2)
            assertTrue(
                rig.loader.snapshot.value!!
                    .isFresh(LaunchPart.Guide),
            )
        }

    @Test
    fun appLaunch_launchLoadingState_retryHasItsOwnTimeout() =
        runTest {
            val rig = LoaderRig(this)
            rig.cache.parts[LaunchPart.Menu] = CachedPart(validBody(LaunchPart.Menu), null)
            rig.cache.parts[LaunchPart.Models] = CachedPart(validBody(LaunchPart.Models), null)
            rig.transport.handler = { _, _ ->
                delay(60_000)
                TransportResult.NotModified
            }
            rig.loader.start()
            advanceTimeBy(10_001)
            runCurrent()
            assertFalse(rig.loader.attemptActive.value) // the first attempt ran out at 10 s
            val retryStart = testScheduler.currentTime
            rig.transport.handler = { part, _ ->
                delay(9_000) // longer than what is left of the first attempt, shorter than its own timeout
                TransportResult.Ok(validBody(part), null)
            }
            val retry = launch { rig.loader.refresh() }
            advanceTimeBy(9_500)
            runCurrent()
            retry.join()
            assertTrue(
                rig.loader.snapshot.value!!
                    .slots.values
                    .all { it.fresh },
            )
            assertTrue(testScheduler.currentTime - retryStart < 10_000)
        }

    @Test
    fun appLaunch_launchLoadingState_aSecondStartDoesNotBeginAnotherAttempt() =
        runTest {
            val rig = LoaderRig(this)
            rig.loader.start()
            advanceUntilIdle()
            val calls = rig.transport.calls.size
            rig.loader.start()
            advanceUntilIdle()
            assertEquals(calls, rig.transport.calls.size)
            assertFalse(rig.loader.attemptActive.value)
        }

    @Test
    fun appLaunch_launchErrorStateWithoutCachedCatalog_menuServerErrorAndModelsOfflineIsOffline() =
        runTest {
            val rig = LoaderRig(this)
            rig.transport.handler = { part, _ ->
                when (part) {
                    LaunchPart.Menu -> {
                        rig.failure(500)
                    }

                    LaunchPart.Models -> {
                        rig.monitor.state.value = false
                        rig.networkFailure
                    }

                    else -> {
                        TransportResult.Ok(validBody(part), null)
                    }
                }
            }
            rig.loader.start()
            advanceUntilIdle()
            val snapshot = rig.loader.snapshot.value!!
            assertEquals(PartFailure.Server, snapshot.slots[LaunchPart.Menu]!!.failure)
            assertEquals(PartFailure.Offline, snapshot.slots[LaunchPart.Models]!!.failure)
            assertEquals(PartFailure.Offline, snapshot.catalogFailure()) // offline wins
            assertFalse(snapshot.isServerErrorWithoutCatalog)
        }

    @Test
    fun appLaunch_launchOfflineStateWithoutCachedCatalog_aStateNotOnlineYetIsGivenOneSecondToBecomeOnline() =
        runTest {
            val rig = LoaderRig(this, online = false)
            rig.loader.start()
            advanceTimeBy(400)
            rig.monitor.state.value = true // validation finished within the first second
            advanceUntilIdle()
            assertEquals(LaunchPart.entries.size, rig.transport.calls.size) // requests were sent
            assertTrue(
                rig.loader.snapshot.value!!
                    .catalogAvailable,
            )
        }

    @Test
    fun appLaunch_launchOfflineStateWithoutCachedCatalog_noRequestsWhenTheConnectionStaysMissing() =
        runTest {
            val rig = LoaderRig(this, online = false)
            rig.loader.start()
            advanceUntilIdle()
            assertEquals(0, rig.transport.calls.size)
            assertEquals(
                PartFailure.Offline,
                rig.loader.snapshot.value!!
                    .catalogFailure(),
            )
            assertTrue(testScheduler.currentTime <= 1_100L) // waited one second, not the full 10
        }
}
