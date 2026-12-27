package com.roomplannerar.core.data.catalog

import com.roomplannerar.core.data.connectivity.ManualRetryPolicy
import com.roomplannerar.core.data.connectivity.ReconnectRetryCoordinator
import com.roomplannerar.core.data.launch.CachedPart
import com.roomplannerar.core.data.launch.FakeCache
import com.roomplannerar.core.data.launch.FakeForeground
import com.roomplannerar.core.data.launch.FakeMonitor
import com.roomplannerar.core.data.launch.LaunchClock
import com.roomplannerar.core.data.launch.LaunchDataLoader
import com.roomplannerar.core.network.ApiOrigin
import com.roomplannerar.core.network.launch.LaunchPart
import com.roomplannerar.core.network.launch.LaunchTransport
import com.roomplannerar.core.network.launch.TransportFailure
import com.roomplannerar.core.network.launch.TransportResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The catalog over the real launch loader: what is kept offline and what is retried. */
class CatalogConnectivityTest {
    private val monitor = FakeMonitor(true)
    private val cache = FakeCache()
    private var respond: (LaunchPart) -> TransportResult = { TransportResult.Ok(body(it), null) }
    private var requests = 0

    private fun body(part: LaunchPart): ByteArray =
        when (part) {
            LaunchPart.ClientConfig -> """{"clients":{}}"""
            LaunchPart.Menu -> defaultMenu
            LaunchPart.Models -> modelsJson(modelJson(101))
            LaunchPart.Tags -> defaultTags
            LaunchPart.Guide -> """{"topics":[]}"""
        }.toByteArray()

    private fun store() = LaunchPart.entries.forEach { cache.parts[it] = CachedPart(body(it), null) }

    private class Fixture(
        val loader: LaunchDataLoader,
        val catalog: CatalogRepository,
    )

    /** The loader lives in the background scope, which `advanceUntilIdle` does not wait for. */
    private fun TestScope.settle() {
        advanceTimeBy(20_000)
        runCurrent()
    }

    private fun TestScope.launchApp(): Fixture {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val foreground = FakeForeground()
        val coordinator = ReconnectRetryCoordinator(monitor, foreground, backgroundScope)
        val transport =
            LaunchTransport { part, _ ->
                requests++
                respond(part)
            }
        val clock =
            object : LaunchClock {
                override fun nanoTime() = testScheduler.currentTime * 1_000_000

                override fun currentTimeMillis() = testScheduler.currentTime
            }
        val loader =
            LaunchDataLoader(
                transport,
                cache,
                monitor,
                foreground,
                coordinator,
                clock,
                {},
                backgroundScope,
                dispatcher,
            )
        val catalog =
            CatalogRepository(
                loader,
                MemorySelection(),
                ManualRetryPolicy(monitor),
                ApiOrigin.of(HOST),
                backgroundScope,
                dispatcher,
            )
        loader.start()
        settle()
        return Fixture(loader, catalog)
    }

    @Test
    fun connectivity_previouslyLoadedDataStaysAvailableOffline_launchOfflineWithStoredData() =
        runTest {
            store()
            monitor.state.value = false
            val app = launchApp()
            assertTrue(app.catalog.state.first() is CatalogState.Content)
            assertEquals(0, requests)
        }

    @Test
    fun modelCatalog_catalogContentComesFromLaunchData_catalogOpenedOfflineWithCachedData() =
        runTest {
            store()
            monitor.state.value = false
            val content = launchApp().catalog.state.first() as CatalogState.Content
            assertEquals("Kitchen", content.selectedRoom.name)
        }

    @Test
    fun connectivity_previouslyLoadedDataStaysAvailableOffline_firstLaunchOfflineWithoutStoredData() =
        runTest {
            monitor.state.value = false
            assertEquals(CatalogState.Offline, launchApp().catalog.state.first())
        }

    @Test
    fun connectivity_previouslyLoadedDataStaysAvailableOffline_refreshFailsWhileStoredDataIsShown() =
        runTest {
            store()
            respond = { TransportResult.Failed(TransportFailure.HttpStatus, 500) }
            val app = launchApp()
            val before = app.catalog.state.first()
            app.loader.refresh()
            settle()
            assertEquals(before, app.catalog.state.first())
            assertTrue(before is CatalogState.Content)
        }

    @Test
    fun connectivity_previouslyLoadedDataStaysAvailableOffline_invalidResponseDoesNotReplaceStoredData() =
        runTest {
            store()
            respond = { TransportResult.Ok("<html>sign in</html>".toByteArray(), null) }
            val app = launchApp()
            assertTrue(app.catalog.state.first() is CatalogState.Content)
            assertTrue(cache.writes.isEmpty())
            assertArrayEquals(body(LaunchPart.Models), cache.parts.getValue(LaunchPart.Models).body)
        }

    @Test
    fun connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_catalogLoadsAfterTheConnectionReturns() =
        runTest {
            monitor.state.value = false
            val app = launchApp()
            assertEquals(CatalogState.Offline, app.catalog.state.first())
            monitor.state.value = true
            settle()
            assertTrue(app.catalog.state.first() is CatalogState.Content)
            assertEquals(LaunchPart.entries.size, requests)
        }

    @Test
    fun connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_retryAfterRestoreFails() =
        runTest {
            monitor.state.value = false
            respond = { TransportResult.Failed(TransportFailure.HttpStatus, 503) }
            val app = launchApp()
            monitor.state.value = true
            settle()
            assertEquals(CatalogState.Error, app.catalog.state.first())
            assertEquals(LaunchPart.entries.size, requests)
        }

    @Test
    fun connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_nothingFailedBeforeTheConnectionWasLost() =
        runTest {
            launchApp()
            val loaded = requests
            monitor.state.value = false
            settle()
            monitor.state.value = true
            settle()
            assertEquals(loaded, requests)
        }
}
