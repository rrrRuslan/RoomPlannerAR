package com.roomplannerar.core.data.launch

import com.roomplannerar.core.network.launch.LaunchPart
import com.roomplannerar.core.network.launch.TransportResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionTest {
    private val body = """{"clients":{"androidNative":{"minVersion":"2.0.0"}}}"""

    private fun kotlinx.coroutines.test.TestScope.setup(
        required: Boolean,
        installed: AppVersion = AppVersion(1, 0, 0),
    ): Triple<LoaderRig, BusyRegistry, Pair<LaunchSession, ForcedUpdateMonitor>> {
        val rig = LoaderRig(this)
        rig.transport.handler = { part, _ ->
            val text = if (part == LaunchPart.ClientConfig && required) body else String(validBody(part))
            TransportResult.Ok(text.toByteArray(), null)
        }
        val busy = BusyRegistry()
        val session = LaunchSession()
        val monitor =
            ForcedUpdateMonitor(
                rig.loader,
                object : InstalledVersion {
                    override val version = installed
                },
                busy,
                session,
                rig.scopeForTests,
            )
        return Triple(rig, busy, session to monitor)
    }

    @Test
    fun appLaunch_cachedLaunchDataIsRefreshedInSession_forcedUpdateAppliesImmediatelyOnARegularScreen() =
        runTest {
            val (rig, _, parts) = setup(required = true)
            val (session, monitor) = parts
            rig.loader.start()
            session.complete()
            advanceUntilIdle()
            assertTrue(monitor.blocking.value)
        }

    @Test
    fun appLaunch_cachedLaunchDataIsRefreshedInSession_forcedUpdateIsDeferredDuringAnArSession() =
        runTest {
            val (rig, busy, parts) = setup(required = true)
            val (session, monitor) = parts
            session.complete()
            val token = busy.acquire(BusyReason.ArSession)
            rig.loader.start()
            advanceUntilIdle()
            assertTrue(monitor.required.value)
            assertFalse(monitor.blocking.value)
            token.release()
            advanceUntilIdle()
            assertTrue(monitor.blocking.value)
        }

    @Test
    fun appLaunch_cachedLaunchDataIsRefreshedInSession_forcedUpdateIsDeferredDuringDesignEditing() =
        runTest {
            val (rig, busy, parts) = setup(required = true)
            val (session, monitor) = parts
            session.complete()
            val editing = busy.acquire(BusyReason.DesignEditing)
            rig.loader.start()
            advanceUntilIdle()
            assertFalse(monitor.blocking.value)
            editing.release()
            editing.release() // idempotent
            advanceUntilIdle()
            assertTrue(monitor.blocking.value)
        }

    @Test
    fun appLaunch_cachedLaunchDataIsRefreshedInSession_forcedUpdateIsDeferredInTheCatalogOpenedFromTheEditor() =
        runTest {
            val (rig, busy, parts) = setup(required = true)
            val (session, monitor) = parts
            session.complete()
            val editor = busy.acquire(BusyReason.DesignEditing)
            val catalogOnTopOfEditor = busy.acquire(BusyReason.DesignEditing) // the catalog is part of editing
            rig.loader.start()
            advanceUntilIdle()
            catalogOnTopOfEditor.release() // closing the catalog returns to the editor: still deferred
            advanceUntilIdle()
            assertFalse(monitor.blocking.value)
            editor.release() // leaving the editor
            advanceUntilIdle()
            assertTrue(monitor.blocking.value)
        }

    @Test
    fun appLaunch_cachedLaunchDataIsRefreshedInSession_noBlockingScreenWhileTheLaunchScreensAreStillShown() =
        runTest {
            val (rig, _, parts) = setup(required = true)
            val (session, monitor) = parts
            rig.loader.start()
            advanceUntilIdle()
            assertTrue(monitor.required.value)
            assertFalse(monitor.blocking.value) // the launch flow shows its own forced screen
            assertFalse(session.completed.value)
        }

    @Test
    fun appLaunch_forcedUpdateBlocksTheApp_freshConfigurationLiftsACachedForcedUpdate() =
        runTest {
            val (rig, _, parts) = setup(required = false)
            val (session, monitor) = parts
            rig.cache.parts[LaunchPart.ClientConfig] = CachedPart(body.toByteArray(), null)
            rig.monitor.state.value = false
            session.complete()
            rig.loader.start()
            advanceUntilIdle()
            assertTrue(monitor.blocking.value) // cached minimum applies offline
            rig.monitor.state.value = true // connection returns, the refresh brings a configuration without a minimum
            advanceUntilIdle()
            assertFalse(monitor.blocking.value)
        }

    @Test
    fun appLaunch_forcedUpdateBlocksTheApp_cachedForcedUpdateStaysWhenRefreshFailsOrStillRequiresIt() =
        runTest {
            val (rig, _, parts) = setup(required = false)
            val (session, monitor) = parts
            rig.cache.parts[LaunchPart.ClientConfig] = CachedPart(body.toByteArray(), null)
            rig.monitor.state.value = false
            session.complete()
            rig.loader.start()
            advanceUntilIdle()
            rig.transport.handler = { _, _ -> rig.failure(500) }
            rig.monitor.state.value = true
            advanceUntilIdle()
            assertTrue(monitor.blocking.value) // refresh failed: the cached minimum stays
            rig.loader.refresh() // a manual refresh that fails again changes nothing
            assertTrue(monitor.blocking.value)
        }
}
