package com.roomplannerar.core.data.connectivity

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionStateTest {
    private fun TestScope.monitor(source: FakeNetworkSource) =
        DefaultConnectivityMonitor(
            source,
            CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)),
        ).also { advanceUntilIdle() }

    @Test
    fun connectivity_ConnectionStateIsTracked_launchWithConnection() =
        runTest(StandardTestDispatcher()) {
            val m = monitor(FakeNetworkSource(NetworkEvent.Snapshot(1, hasInternet = true)))
            assertTrue(m.isOnline.value)
        }

    @Test
    fun connectivity_ConnectionStateIsTracked_launchWithoutConnection() =
        runTest(StandardTestDispatcher()) {
            val m = monitor(FakeNetworkSource(NetworkEvent.Snapshot(null, hasInternet = false)))
            assertFalse(m.isOnline.value)
        }

    @Test
    fun connectivity_ConnectionStateIsTracked_switchingNetworksKeepsConnection() =
        runTest(StandardTestDispatcher()) {
            val source = FakeNetworkSource(NetworkEvent.Snapshot(1, hasInternet = true))
            val m = monitor(source)
            // The system announces the new default network first, then drops the old one.
            source.flow.tryEmit(NetworkEvent.Available(2))
            advanceUntilIdle()
            assertTrue(m.isOnline.value)
            source.flow.tryEmit(NetworkEvent.Capabilities(2, hasInternet = true))
            source.flow.tryEmit(NetworkEvent.Lost(1))
            advanceUntilIdle()
            assertTrue(m.isOnline.value)
            source.flow.tryEmit(NetworkEvent.Lost(2))
            advanceUntilIdle()
            assertFalse(m.isOnline.value)
        }

    @Test
    fun connectivity_ConnectionStateIsTracked_stateChangedInBackgroundIsReadOnRefresh() =
        runTest(StandardTestDispatcher()) {
            val source = FakeNetworkSource(NetworkEvent.Snapshot(1, hasInternet = true))
            val m = monitor(source)
            source.current = NetworkEvent.Snapshot(null, hasInternet = false) // missed callback while in background
            m.refresh()
            advanceUntilIdle()
            assertFalse(m.isOnline.value)
        }

    /** The collector runs on another dispatcher: [StandardTestDispatcher] keeps it waiting like a busy thread. */
    private fun TestScope.monitorWithSlowCollector(source: FakeNetworkSource) =
        DefaultConnectivityMonitor(
            source,
            CoroutineScope(backgroundScope.coroutineContext + StandardTestDispatcher(testScheduler)),
        )

    @Test
    fun connectivity_ConnectionStateIsTracked_refreshBeforeTheCollectorStartsIsNotLost() =
        runTest(StandardTestDispatcher()) {
            val source = FakeNetworkSource(NetworkEvent.Snapshot(1, hasInternet = true))
            val m = monitorWithSlowCollector(source)
            source.current = NetworkEvent.Snapshot(null, hasInternet = false)
            m.refresh()
            runCurrent()
            assertFalse(m.isOnline.value)
        }

    @Test
    fun connectivity_ConnectionStateIsTracked_refreshReadsTheStateWhenItIsApplied() =
        runTest(StandardTestDispatcher()) {
            val source = FakeNetworkSource(NetworkEvent.Snapshot(1, hasInternet = true))
            val m = monitorWithSlowCollector(source)
            runCurrent()
            m.refresh()
            source.current = NetworkEvent.Snapshot(null, hasInternet = false) // lost before the refresh is applied
            runCurrent()
            assertFalse(m.isOnline.value)
        }

    @Test
    fun connectivity_ConnectionStateIsTracked_networkWithoutInternetAccessIsOffline() =
        runTest(StandardTestDispatcher()) {
            val source = FakeNetworkSource(NetworkEvent.Snapshot(1, hasInternet = true))
            val m = monitor(source)
            source.flow.tryEmit(NetworkEvent.Capabilities(1, hasInternet = false)) // captive portal, not validated
            advanceUntilIdle()
            assertFalse(m.isOnline.value)
            source.flow.tryEmit(NetworkEvent.Capabilities(1, hasInternet = true))
            advanceUntilIdle()
            assertTrue(m.isOnline.value)
        }

    @Test
    fun connectivity_ConnectionStateIsTracked_snapshotWithNetworkButNoInternetIsOffline() =
        runTest(StandardTestDispatcher()) {
            val m = monitor(FakeNetworkSource(NetworkEvent.Snapshot(3, hasInternet = false)))
            assertFalse(m.isOnline.value)
        }
}
