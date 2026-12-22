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

internal const val ID = "123e4567-e89b-12d3-a456-426614174000"

internal fun validBody(part: LaunchPart): ByteArray =
    when (part) {
        LaunchPart.ClientConfig -> """{"clients":{"androidNative":{"minVersion":"1.0.0"}}}"""
        LaunchPart.Menu -> """{"rooms":[],"categories":[]}"""
        LaunchPart.Models -> """{"models":[{"id":"$ID","name":"Sofa"}]}"""
        LaunchPart.Tags -> """{"tagTypes":[],"tags":[]}"""
        LaunchPart.Guide -> """{"topics":[]}"""
    }.toByteArray()

internal class FakeMonitor(
    online: Boolean,
) : ConnectivityMonitor {
    val state = MutableStateFlow(online)
    override val isOnline: StateFlow<Boolean> = state

    override fun refresh() = Unit
}

internal class FakeForeground(
    value: Boolean = true,
) : AppForegroundState {
    val state = MutableStateFlow(value)
    override val isForeground: StateFlow<Boolean> = state
}

internal class FakeCache : LaunchCacheStore {
    val parts = HashMap<LaunchPart, CachedPart>()
    val writes = mutableListOf<LaunchPart>()

    /** Thrown by [read] when set. */
    var readFailure: Exception? = null

    override fun read(part: LaunchPart): CachedPart? {
        readFailure?.let { throw it }
        return parts[part]
    }

    override fun write(
        part: LaunchPart,
        etag: String?,
        body: ByteArray,
        savedAtMillis: Long,
    ): Boolean {
        writes += part
        parts[part] = CachedPart(body, etag)
        return true
    }

    override fun cleanTemporaryFiles() = Unit
}

internal class FakeTransport : LaunchTransport {
    val calls = mutableListOf<Pair<LaunchPart, String?>>()
    var handler: suspend (LaunchPart, String?) -> TransportResult = { part, _ ->
        TransportResult.Ok(validBody(part), "\"etag-${part.name}\"")
    }

    override suspend fun fetch(
        part: LaunchPart,
        ifNoneMatch: String?,
    ): TransportResult {
        calls += part to ifNoneMatch
        return handler(part, ifNoneMatch)
    }

    fun count(part: LaunchPart) = calls.count { it.first == part }
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class LoaderRig(
    val testScope: TestScope,
    online: Boolean = true,
) {
    val transport = FakeTransport()
    val cache = FakeCache()
    val monitor = FakeMonitor(online)
    val foreground = FakeForeground()
    private val io = StandardTestDispatcher(testScope.testScheduler)

    // Not backgroundScope: advanceUntilIdle() does not wait for background work.
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + io)
    val scopeForTests: CoroutineScope get() = scope
    val retry = ReconnectRetryCoordinator(monitor, foreground, scope)

    /** Time that passed on the monotonic clock while the scheduler stood still (the device slept). */
    var sleptMillis = 0L
    val loader =
        LaunchDataLoader(
            transport,
            cache,
            monitor,
            foreground,
            retry,
            object : LaunchClock {
                override fun nanoTime() = (testScope.testScheduler.currentTime + sleptMillis) * 1_000_000L

                override fun currentTimeMillis() = testScope.testScheduler.currentTime
            },
            { },
            scope,
            io,
        )

    fun failure(code: Int) = TransportResult.Failed(TransportFailure.HttpStatus, code)

    val networkFailure = TransportResult.Failed(TransportFailure.Network)
}

@OptIn(ExperimentalCoroutinesApi::class)
class LaunchDataLoaderTest {
    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_everyOperationIsCalledOnce() =
        runTest {
            val rig = LoaderRig(this)
            rig.loader.start()
            rig.loader.start()
            val joined = launch { rig.loader.refresh() } // joins the running attempt
            advanceUntilIdle()
            joined.join()
            LaunchPart.entries.forEach { assertEquals(it.name, 1, rig.transport.count(it)) }
            assertTrue(
                rig.loader.snapshot.value!!
                    .slots.values
                    .all { it.fresh },
            )
        }

    @Test
    fun appLaunch_launchDataCache_successfulLoadRefreshesTheCacheAndSendsTheStoredEtag() =
        runTest {
            val rig = LoaderRig(this)
            rig.cache.parts[LaunchPart.Models] = CachedPart(validBody(LaunchPart.Models), "\"old\"")
            rig.transport.handler = { part, etag ->
                if (etag != null) TransportResult.NotModified else TransportResult.Ok(validBody(part), "\"new\"")
            }
            rig.loader.start()
            advanceUntilIdle()
            assertEquals(
                "\"old\"",
                rig.transport.calls
                    .single { it.first == LaunchPart.Models }
                    .second,
            )
            val snapshot = rig.loader.snapshot.value!!
            assertTrue(snapshot.isFresh(LaunchPart.Models)) // 304 is fresh data
            assertFalse(LaunchPart.Models in rig.cache.writes) // 304 writes nothing
            assertTrue(LaunchPart.Menu in rig.cache.writes)
        }

    @Test
    fun appLaunch_launchDataCache_serverErrorWithCacheKeepsTheCachedCatalog() =
        runTest {
            val rig = LoaderRig(this)
            rig.cache.parts[LaunchPart.Menu] = CachedPart(validBody(LaunchPart.Menu), null)
            rig.cache.parts[LaunchPart.Models] = CachedPart(validBody(LaunchPart.Models), null)
            rig.transport.handler = { _, _ -> rig.failure(500) }
            rig.loader.start()
            advanceUntilIdle()
            val snapshot = rig.loader.snapshot.value!!
            assertTrue(snapshot.catalogAvailable)
            assertFalse(snapshot.isFresh(LaunchPart.Menu))
            assertEquals(PartFailure.Server, snapshot.slots[LaunchPart.Menu]!!.failure)
            assertTrue(rig.cache.writes.isEmpty())
        }

    @Test
    fun appLaunch_launchDataCache_offlineLaunchSendsNoRequestsAndKeepsTheCache() =
        runTest {
            val rig = LoaderRig(this, online = false)
            rig.cache.parts[LaunchPart.Menu] = CachedPart(validBody(LaunchPart.Menu), null)
            rig.loader.start()
            advanceUntilIdle()
            assertTrue(rig.transport.calls.isEmpty())
            val snapshot = rig.loader.snapshot.value!!
            assertEquals(PartFailure.Offline, snapshot.slots[LaunchPart.Models]!!.failure)
            assertEquals(PartFailure.Offline, snapshot.catalogFailure())
            assertNull(snapshot.body(LaunchPart.Models))
            assertTrue(snapshot.body(LaunchPart.Menu) != null)
        }

    @Test
    fun appLaunch_launchLoadingState_timeoutFallsBackToCachedDataAfterTenSeconds() =
        runTest {
            val rig = LoaderRig(this)
            rig.cache.parts[LaunchPart.Menu] = CachedPart(validBody(LaunchPart.Menu), null)
            rig.cache.parts[LaunchPart.Models] = CachedPart(validBody(LaunchPart.Models), null)
            rig.transport.handler = { _, _ ->
                delay(30_000)
                TransportResult.Ok(ByteArray(0), null)
            }
            rig.loader.start()
            advanceTimeBy(9_999)
            assertTrue(rig.loader.attemptActive.value)
            advanceTimeBy(2)
            advanceUntilIdle()
            assertFalse(rig.loader.attemptActive.value)
            val snapshot = rig.loader.snapshot.value!!
            assertTrue(snapshot.catalogAvailable)
            assertEquals(PartFailure.Server, snapshot.slots[LaunchPart.Menu]!!.failure)
            assertTrue(testScheduler.currentTime <= 10_001L) // no request waited for its own 30 s
        }

    @Test
    fun appLaunch_launchLoadingState_timeoutWithoutCacheIsAServerErrorWhenConnected() =
        runTest {
            val rig = LoaderRig(this)
            rig.transport.handler = { _, _ ->
                delay(60_000)
                TransportResult.NotModified
            }
            rig.loader.start()
            advanceUntilIdle()
            assertEquals(
                PartFailure.Server,
                rig.loader.snapshot.value!!
                    .catalogFailure(),
            )
        }

    @Test
    fun appLaunch_launchLoadingState_timeoutWhenTheConnectionWasLostIsOffline() =
        runTest {
            val rig = LoaderRig(this)
            rig.transport.handler = { _, _ ->
                delay(60_000)
                TransportResult.NotModified
            }
            rig.loader.start()
            advanceTimeBy(3_000)
            rig.monitor.state.value = false
            advanceUntilIdle()
            assertEquals(
                PartFailure.Offline,
                rig.loader.snapshot.value!!
                    .catalogFailure(),
            )
        }

    @Test
    fun appLaunch_launchLoadingState_responseAfterTheDeadlineIsDiscarded() =
        runTest {
            val rig = LoaderRig(this)
            rig.transport.handler = { part, _ ->
                if (part == LaunchPart.Models) {
                    delay(10_000) // answers exactly at the deadline
                }
                TransportResult.Ok(validBody(part), null)
            }
            rig.loader.start()
            advanceUntilIdle()
            val snapshot = rig.loader.snapshot.value!!
            assertFalse(snapshot.isFresh(LaunchPart.Models))
            assertTrue(snapshot.isFresh(LaunchPart.Menu)) // completed parts stay fresh
        }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_oneInvalidPartDoesNotFailTheRest() =
        runTest {
            val rig = LoaderRig(this)
            rig.transport.handler = { part, _ ->
                TransportResult.Ok(if (part == LaunchPart.Tags) "[]".toByteArray() else validBody(part), null)
            }
            rig.loader.start()
            advanceUntilIdle()
            val snapshot = rig.loader.snapshot.value!!
            assertTrue(snapshot.catalogAvailable)
            assertNull(snapshot.body(LaunchPart.Tags)) // invalid part without cache is missing
            assertEquals(PartFailure.Server, snapshot.slots[LaunchPart.Tags]!!.failure)
            assertFalse(LaunchPart.Tags in rig.cache.writes) // an invalid response never replaces stored data
        }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_notModifiedWithoutCachedBodyIsMissing() =
        runTest {
            val rig = LoaderRig(this)
            rig.transport.handler = { part, _ ->
                if (part == LaunchPart.Guide) TransportResult.NotModified else TransportResult.Ok(validBody(part), null)
            }
            rig.loader.start()
            advanceUntilIdle()
            assertEquals(1, rig.transport.count(LaunchPart.Guide)) // no second request in the same attempt
            assertNull(
                rig.loader.snapshot.value!!
                    .body(LaunchPart.Guide),
            )
        }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_missingClientConfigStillLaunches() =
        runTest {
            val rig = LoaderRig(this)
            rig.transport.handler = { part, _ ->
                if (part == LaunchPart.ClientConfig) rig.failure(503) else TransportResult.Ok(validBody(part), null)
            }
            rig.loader.start()
            advanceUntilIdle()
            val snapshot = rig.loader.snapshot.value!!
            assertTrue(snapshot.catalogAvailable)
            assertNull(snapshot.clientConfig)
        }

    @Test
    fun appLaunch_cachedLaunchDataIsRefreshedInSession_refreshAfterTheConnectionReturnsLoadsOnlyMissingParts() =
        runTest {
            val rig = LoaderRig(this, online = false)
            rig.loader.start()
            advanceUntilIdle()
            assertTrue(rig.transport.calls.isEmpty())
            rig.monitor.state.value = true
            advanceUntilIdle()
            assertEquals(5, rig.transport.calls.size)
            assertTrue(
                rig.loader.snapshot.value!!
                    .slots.values
                    .all { it.fresh },
            )
            // A later restore must not repeat successful requests.
            rig.monitor.state.value = false
            advanceUntilIdle()
            rig.monitor.state.value = true
            advanceUntilIdle()
            assertEquals(5, rig.transport.calls.size)
        }

    @Test
    fun appLaunch_cachedLaunchDataIsRefreshedInSession_refreshFailsOnceAndDoesNotLoop() =
        runTest {
            val rig = LoaderRig(this, online = false)
            rig.loader.start()
            advanceUntilIdle()
            rig.transport.handler = { _, _ -> rig.failure(500) }
            rig.monitor.state.value = true
            advanceUntilIdle()
            assertEquals(5, rig.transport.calls.size) // one attempt for this restore
            rig.monitor.state.value = false
            advanceUntilIdle()
            rig.monitor.state.value = true
            advanceUntilIdle()
            assertEquals(5, rig.transport.calls.size) // server reason: no more automatic attempts in the session
        }

    @Test
    fun appLaunch_cachedLaunchDataIsRefreshedInSession_noRefreshAfterAServerErrorLaunch() =
        runTest {
            val rig = LoaderRig(this)
            rig.transport.handler = { _, _ -> rig.failure(500) }
            rig.loader.start()
            advanceUntilIdle()
            rig.monitor.state.value = false
            advanceUntilIdle()
            rig.monitor.state.value = true
            advanceUntilIdle()
            assertEquals(5, rig.transport.calls.size)
        }

    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_manualRetryRequestsOnlyPartsThatAreNotFresh() =
        runTest {
            val rig = LoaderRig(this)
            rig.transport.handler = { part, _ ->
                if (part == LaunchPart.Tags) rig.failure(500) else TransportResult.Ok(validBody(part), null)
            }
            rig.loader.start()
            advanceUntilIdle()
            rig.transport.handler = { part, _ -> TransportResult.Ok(validBody(part), null) }
            val result = rig.loader.refresh()
            assertEquals(2, rig.transport.count(LaunchPart.Tags))
            assertEquals(1, rig.transport.count(LaunchPart.Menu))
            assertArrayEquals(validBody(LaunchPart.Tags), result.body(LaunchPart.Tags))
        }

    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_connectionFailureWithTheStateStillConnectedIsAServerError() =
        runTest {
            val rig = LoaderRig(this)
            rig.transport.handler = { _, _ -> rig.networkFailure }
            rig.loader.start()
            advanceUntilIdle()
            assertEquals(
                PartFailure.Server,
                rig.loader.snapshot.value!!
                    .catalogFailure(),
            )
        }

    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_connectionFailureOnceTheStateTurnsOfflineIsOffline() =
        runTest {
            val rig = LoaderRig(this)
            rig.transport.handler = { _, _ ->
                rig.testScope.launch {
                    delay(300)
                    rig.monitor.state.value = false
                }
                rig.networkFailure
            }
            rig.loader.start()
            advanceUntilIdle()
            assertEquals(
                PartFailure.Offline,
                rig.loader.snapshot.value!!
                    .catalogFailure(),
            )
        }

    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_aRetryStartedByTheReportKeepsTheAttemptFlagSet() =
        runTest {
            val rig = LoaderRig(this)
            val release = CompletableDeferred<Unit>()
            val io = StandardTestDispatcher(testScheduler)
            val scope = CoroutineScope(SupervisorJob() + io)
            // The coordinator runs the retry in the caller's thread, so it starts inside the report of the
            // first attempt, before that attempt has completed.
            val retry = ReconnectRetryCoordinator(rig.monitor, FakeForeground(), CoroutineScope(Dispatchers.Unconfined))
            val loader =
                LaunchDataLoader(
                    rig.transport,
                    rig.cache,
                    rig.monitor,
                    rig.foreground,
                    retry,
                    object : LaunchClock {
                        override fun nanoTime() = testScheduler.currentTime * 1_000_000L

                        override fun currentTimeMillis() = testScheduler.currentTime
                    },
                    { },
                    scope,
                    io,
                )
            rig.transport.handler = { part, _ ->
                if (rig.transport.calls.size <= LaunchPart.entries.size) {
                    // The connection drops and returns during the attempt: the failure counts as offline.
                    if (rig.monitor.state.value) {
                        rig.monitor.state.value = false
                        yield()
                        rig.monitor.state.value = true
                        yield()
                    }
                    rig.networkFailure
                } else {
                    release.await()
                    TransportResult.Ok(validBody(part), "\"etag-${part.name}\"")
                }
            }
            loader.start()
            advanceTimeBy(1_000)
            runCurrent()
            assertTrue(rig.transport.calls.size > LaunchPart.entries.size) // the second attempt has started
            assertTrue(loader.attemptActive.value)
            release.complete(Unit)
            advanceUntilIdle()
            assertFalse(loader.attemptActive.value)
        }

    @Test
    fun appLaunch_launchLoadingState_deadlinePassedWhileTheDeviceSleptEndsTheAttemptOnReturn() =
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
    fun appLaunch_launchLoadingState_returnBeforeTheDeadlineDoesNotEndTheAttempt() =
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
