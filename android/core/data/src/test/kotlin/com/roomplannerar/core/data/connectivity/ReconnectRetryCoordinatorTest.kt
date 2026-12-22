package com.roomplannerar.core.data.connectivity

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ReconnectRetryCoordinatorTest {
    private val monitor = FakeMonitor(online = true)
    private val foreground = FakeForeground()

    private fun kotlinx.coroutines.test.TestScope.coordinator() =
        ReconnectRetryCoordinator(
            monitor,
            foreground,
            CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)),
        ).also { advanceUntilIdle() }

    private fun kotlinx.coroutines.test.TestScope.restore() {
        monitor.state.value = false
        advanceUntilIdle()
        monitor.state.value = true
        advanceUntilIdle()
    }

    @Test
    fun connectivity_FailedLoadsAreRetried_catalogLoadsAfterConnectionReturns() =
        runTest {
            val c = coordinator()
            monitor.state.value = false
            advanceUntilIdle()
            var calls = 0
            c.markFailed("catalog") { calls++ }
            advanceUntilIdle()
            assertEquals(0, calls)
            monitor.state.value = true
            advanceUntilIdle()
            assertEquals(1, calls)
        }

    @Test
    fun connectivity_FailedLoadsAreRetried_nothingFailedMeansNoRepeatedRequests() =
        runTest {
            val c = coordinator()
            var requests = 0
            val load = {
                requests++
                c.markSucceeded("catalog") // the load succeeded: nothing is registered for a retry
            }
            load()
            restore()
            assertEquals(1, requests)
        }

    @Test
    fun connectivity_FailedLoadsAreRetried_cancelledLoadIsNotRetried() =
        runTest {
            val c = coordinator()
            monitor.state.value = false
            advanceUntilIdle()
            var calls = 0
            c.markFailed("catalog") { calls++ }
            c.cancel("catalog")
            monitor.state.value = true
            advanceUntilIdle()
            assertEquals(0, calls)
        }

    @Test
    fun connectivity_FailedLoadsAreRetried_succeededLoadsAreNotRepeated() =
        runTest {
            val c = coordinator()
            var calls = 0
            monitor.state.value = false
            advanceUntilIdle()
            c.markFailed("catalog") { calls++ }
            c.markSucceeded("catalog")
            monitor.state.value = true
            advanceUntilIdle()
            assertEquals(0, calls)
        }

    @Test
    fun connectivity_FailedLoadsAreRetried_sameDataOnSeveralScreensIsRequestedOnce() =
        runTest {
            val c = coordinator()
            monitor.state.value = false
            advanceUntilIdle()
            var calls = 0
            c.markFailed("catalog") { calls++ } // first screen
            c.markFailed("catalog") { calls++ } // second screen, same data key
            monitor.state.value = true
            advanceUntilIdle()
            assertEquals(1, calls)
        }

    @Test
    fun connectivity_FailedLoadsAreRetried_failedRetryIsNotRepeatedInALoop() =
        runTest {
            val c = coordinator()
            monitor.state.value = false
            advanceUntilIdle()
            var calls = 0
            c.markFailed("catalog") {
                calls++
                error("server unavailable")
            }
            monitor.state.value = true
            advanceUntilIdle()
            assertEquals(1, calls)
            foreground.state.value = false
            advanceUntilIdle()
            foreground.state.value = true // returning to the foreground is not a restore
            advanceUntilIdle()
            assertEquals(1, calls)
            restore() // the next restore without a new failure registration does nothing either
            assertEquals(1, calls)
        }

    @Test
    fun connectivity_FailedLoadsAreRetried_restoredInBackgroundRetriesOnReturnToForeground() =
        runTest {
            val c = coordinator()
            monitor.state.value = false
            advanceUntilIdle()
            var calls = 0
            c.markFailed("catalog") { calls++ }
            foreground.state.value = false
            monitor.state.value = true
            advanceUntilIdle()
            assertEquals(0, calls)
            foreground.state.value = true
            advanceUntilIdle()
            assertEquals(1, calls)
        }

    @Test
    fun connectivity_FailedLoadsAreRetried_noParallelDuplicateWhileRetryIsRunning() =
        runTest {
            val c = coordinator()
            val gate = CompletableDeferred<Unit>()
            var calls = 0
            monitor.state.value = false
            advanceUntilIdle()
            c.markFailed("catalog") {
                calls++
                gate.await()
            }
            monitor.state.value = true
            advanceUntilIdle()
            // while the first retry still runs, the data fails again and another restore happens
            monitor.state.value = false
            advanceUntilIdle()
            c.markFailed("catalog") { calls++ }
            monitor.state.value = true
            advanceUntilIdle()
            assertEquals(1, calls)
            gate.complete(Unit)
            advanceUntilIdle()
        }

    @Test
    fun connectivity_FailedLoadsAreRetried_failureWhileOnlineWithoutRestoreIsNotRetried() =
        runTest {
            val c = coordinator()
            var calls = 0
            c.markFailed("catalog") { calls++ } // e.g. server error while connected
            foreground.state.value = false
            advanceUntilIdle()
            foreground.state.value = true
            advanceUntilIdle()
            assertEquals(0, calls)
        }

    @Test
    fun connectivity_FailedLoadsAreRetried_failureRegisteredAfterRestoreStartsAttemptAtOnce() =
        runTest {
            val c = coordinator()
            monitor.state.value = false
            advanceUntilIdle()
            monitor.state.value = true // the connection returned while the request was still failing
            advanceUntilIdle()
            var calls = 0
            c.markFailed("catalog") { calls++ }
            advanceUntilIdle()
            assertEquals(1, calls)
        }

    @Test
    fun connectivity_FailedLoadsAreRetried_oneAttemptPerRestoreEvenIfItFailsOffline() =
        runTest {
            val c = coordinator()
            monitor.state.value = false
            advanceUntilIdle()
            monitor.state.value = true
            advanceUntilIdle()
            var calls = 0
            c.markFailed("catalog") { calls++ }
            advanceUntilIdle()
            c.markFailed("catalog") { calls++ } // the attempt failed again: no loop within the same restore
            advanceUntilIdle()
            assertEquals(1, calls)
            restore() // the next restore gives the next attempt
            assertEquals(2, calls)
        }

    @Test
    fun connectivity_FailedLoadsAreRetried_keyWithRunningAttemptIsNotLostAcrossARestore() =
        runTest {
            val c = coordinator()
            val gate = CompletableDeferred<Unit>()
            var calls = 0
            monitor.state.value = false
            advanceUntilIdle()
            c.markFailed("catalog") {
                calls++
                gate.await()
            }
            monitor.state.value = true
            advanceUntilIdle()
            monitor.state.value = false // lost and restored again while the attempt runs
            advanceUntilIdle()
            c.markFailed("catalog") { calls++ }
            monitor.state.value = true
            advanceUntilIdle()
            assertEquals(1, calls)
            gate.complete(Unit) // the first attempt ends; the key waited and now starts its attempt of the new restore
            advanceUntilIdle()
            assertEquals(2, calls)
        }
}
