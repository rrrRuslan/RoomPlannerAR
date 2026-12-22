package com.roomplannerar.core.data.launch

import com.roomplannerar.core.network.launch.LaunchPart
import com.roomplannerar.core.network.launch.TransportResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class LaunchDataLoaderIsolationTest {
    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_anUnexpectedFailureOfOnePartKeepsTheFreshOthers() =
        runTest {
            val rig = LoaderRig(this)
            rig.transport.handler = { part, _ ->
                if (part == LaunchPart.Models) error("boom") else TransportResult.Ok(validBody(part), null)
            }
            rig.loader.start()
            advanceUntilIdle()
            val slots =
                rig.loader.snapshot.value!!
                    .slots
            assertEquals(PartFailure.Server, slots[LaunchPart.Models]!!.failure)
            LaunchPart.entries.filter { it != LaunchPart.Models }.forEach {
                assertTrue(it.name, slots[it]!!.fresh)
            }
        }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_anUnreadableCacheCopyOfOnePartDoesNotFailTheOthers() =
        runTest {
            val rig = LoaderRig(this)
            rig.cache.onRead = { if (it == LaunchPart.Tags) throw java.io.IOException("unreadable") }
            rig.loader.start()
            advanceUntilIdle()
            val slots =
                rig.loader.snapshot.value!!
                    .slots
            assertEquals(PartFailure.Server, slots[LaunchPart.Tags]!!.failure)
            assertTrue(slots[LaunchPart.Menu]!!.fresh)
            assertTrue(slots[LaunchPart.Models]!!.fresh)
        }

    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_aSlowCacheReadOfOnePartDoesNotDelayTheOtherRequests() {
        val gate = CountDownLatch(1)
        runBlocking {
            val rig = LoaderRig(TestScope(), ioOverride = Dispatchers.IO)
            rig.cache.onRead = { if (it == LaunchPart.Menu) gate.await(10, TimeUnit.SECONDS) }
            rig.loader.start()
            val others = LaunchPart.entries.filter { it != LaunchPart.Menu }
            // The requests of the other parts go out while the Menu copy is still being read.
            withTimeout(5_000) { while (others.any { rig.transport.count(it) == 0 }) delay(10) }
            assertEquals(0, rig.transport.count(LaunchPart.Menu))
            assertFalse(rig.loader.snapshot.value != null)
            gate.countDown()
            withTimeout(5_000) { while (rig.loader.snapshot.value == null) delay(10) }
            assertEquals(1, rig.transport.count(LaunchPart.Menu))
            assertTrue(
                rig.loader.snapshot.value!!
                    .slots.values
                    .all { it.fresh },
            )
        }
    }
}
