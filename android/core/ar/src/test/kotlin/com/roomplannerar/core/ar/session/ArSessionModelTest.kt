package com.roomplannerar.core.ar.session

import com.roomplannerar.core.ar.session.ArSessionState.Failed
import com.roomplannerar.core.ar.session.ArSessionState.Running
import com.roomplannerar.core.ar.session.ArSessionState.Starting
import com.roomplannerar.core.ar.setup.CameraPose
import com.roomplannerar.core.ar.setup.SceneSetupState
import com.roomplannerar.core.ar.setup.Vector3
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ARCore does not run on the JVM or the emulator: these tests cover the rules around it. */
class ArSessionModelTest {
    private val model = ArSessionModel()
    private var time = 0L

    @Test
    fun arSessionSetup_arSessionStartStates_sessionStarts() {
        assertTrue(model.onCameraStarting(hasPermission = true))
        // ARCore runs, but the camera has not given an image yet.
        model.onFrame(0, AHEAD, ArTracking.INITIALIZING)
        assertEquals(Starting, model.state.value)

        frame(ArTracking.INITIALIZING)
        assertEquals(startPosition(ArTracking.INITIALIZING, actionsEnabled = false), model.state.value)

        frame()
        assertEquals(startPosition(ArTracking.NORMAL, actionsEnabled = true), model.state.value)
    }

    @Test
    fun arSessionSetup_arSessionStartStates_cameraIsBusy() {
        repeat(9) { second() }
        assertEquals(Starting, model.state.value)
        second()

        assertEquals(Failed(ArSessionError.CAMERA_UNAVAILABLE), model.state.value)
    }

    @Test
    fun arSessionSetup_arSessionStartStates_backgroundDoesNotCountAsABusyCamera() {
        repeat(9) { second() }
        model.onPaused()
        assertEquals(Starting, model.state.value)

        assertTrue(model.onCameraStarting(hasPermission = true))
        repeat(9) { second() }

        assertEquals(Starting, model.state.value)
    }

    @Test
    fun arSessionSetup_arSessionStartStates_retryAfterTheCameraIsReleased() {
        model.retry()
        repeat(10) { second() }
        model.retry()
        assertEquals(Starting, model.state.value)

        // The time without images starts again.
        assertTrue(model.onCameraStarting(hasPermission = true))
        repeat(9) { second() }
        frame()

        assertEquals(startPosition(ArTracking.NORMAL, actionsEnabled = true), model.state.value)
    }

    @Test
    fun arSessionSetup_arSessionFailure_cameraStopsInARunningSession() {
        frame()
        repeat(9) { second() }
        frame()
        repeat(9) { second() }
        assertTrue(model.state.value is Running)

        // ARCore repeats the last frame while another app holds the camera.
        model.onFrame(time, AHEAD, ArTracking.INITIALIZING)
        assertEquals(ArTracking.INITIALIZING, (model.state.value as Running).tracking)
        second()

        assertEquals(Failed(ArSessionError.RUNTIME_FAILED), model.state.value)
    }

    @Test
    fun arSessionSetup_arSessionFailure_sessionFailsDuringTheSurroundingsScan() {
        frame()
        model.skip()
        assertNotNull(model.grid)

        model.onFailed(ArSessionError.RUNTIME_FAILED)
        // The first error stays, and only Retry leaves it.
        model.onFailed(ArSessionError.UNKNOWN)
        frame()
        model.onPaused()
        model.restart()

        assertEquals(Failed(ArSessionError.RUNTIME_FAILED), model.state.value)
        assertFalse(model.onCameraStarting(hasPermission = true))
        assertNull(model.grid)

        model.retry()
        frame()
        assertEquals(startPosition(ArTracking.NORMAL, actionsEnabled = true), model.state.value)
    }

    @Test
    fun arSessionSetup_backgroundingAndReturning_backgroundDuringTheSurroundingsScan() {
        frame()
        model.skip()
        frame()
        val scanning = (model.state.value as Running).setup
        val covered = model.grid?.progress ?: 0.0
        assertTrue(covered > 0)

        model.onPaused()
        assertEquals(Running(ArTracking.INITIALIZING, scanning), model.state.value)

        time += 600_000
        assertTrue(model.onCameraStarting(hasPermission = true))
        frame(ArTracking.INITIALIZING)
        frame()
        // The time off the grid and in the background is not counted: no hint.
        assertEquals(Running(ArTracking.NORMAL, scanning), model.state.value)
        assertEquals(covered, model.grid?.progress ?: 0.0, 0.0)
    }

    @Test
    fun arSessionSetup_backgroundingAndReturning_recreatedActivityStartsFromTheStartPosition() {
        model.onWorldCreated()
        assertEquals(Starting, model.state.value)
        frame()
        model.skip()
        model.onSnapshot(SNAPSHOT)
        model.onPaused()

        model.onWorldCreated()

        assertEquals(startPosition(ArTracking.INITIALIZING, actionsEnabled = false), model.state.value)
        assertNull(model.grid)
        assertNull(model.startViewSnapshot())
    }

    @Test
    fun arSessionSetup_startPositionStep_instructionPausesInTheBackground() {
        frame()
        model.scan()
        repeat(49) { frame() }
        model.onPaused()
        time += 60_000
        frame()
        assertEquals(Running(ArTracking.NORMAL, SceneSetupState.Instruction), model.state.value)

        frame()
        assertEquals(Running(ArTracking.NORMAL, SceneSetupState.Scanning()), model.state.value)
    }

    @Test
    fun arSessionSetup_startPositionStep_nothingStartsWithoutTracking() {
        frame(ArTracking.INITIALIZING)

        model.scan()
        model.skip()

        assertEquals(startPosition(ArTracking.INITIALIZING, actionsEnabled = false), model.state.value)
        assertNull(model.grid)
        assertFalse(model.needsSnapshot)
    }

    @Test
    fun arSessionSetup_readyForPlacementState_okAfterSuccess() {
        completeScan()
        model.scan()
        assertEquals(Running(ArTracking.NORMAL, SceneSetupState.Completed), model.state.value)

        model.confirm()

        assertEquals(Running(ArTracking.NORMAL, SceneSetupState.ReadyForPlacement), model.state.value)
    }

    @Test
    fun arSessionSetup_limitedTrackingInTheEditor_noRestartInTheEditor() {
        completeScan()
        model.restart()
        assertEquals(Running(ArTracking.NORMAL, SceneSetupState.Completed), model.state.value)
        model.confirm()
        frame(ArTracking.INSUFFICIENT_FEATURES)

        model.restart()

        val editor = Running(ArTracking.INSUFFICIENT_FEATURES, SceneSetupState.ReadyForPlacement)
        assertEquals(editor, model.state.value)
        assertArrayEquals(SNAPSHOT, model.startViewSnapshot())
    }

    @Test
    fun arSessionSetup_backgroundingAndReturning_newArCoreSessionLeavesTheEditor() {
        completeScan()
        model.confirm()

        model.onWorldCreated()

        assertEquals(startPosition(ArTracking.INITIALIZING, actionsEnabled = false), model.state.value)
        assertNull(model.startViewSnapshot())
    }

    @Test
    fun arSessionSetup_arSessionFailure_newSessionMayHaveAnEarlierClock() {
        time = 1_000_000
        frame()
        model.onFailed(ArSessionError.RUNTIME_FAILED)
        model.retry()
        time = 0
        frame()
        assertEquals(startPosition(ArTracking.NORMAL, actionsEnabled = true), model.state.value)

        // The same when Android recreates the activity: the new images count, so the camera is not lost.
        time = 1_000_000
        frame()
        model.onWorldCreated()
        time = 0
        repeat(20) {
            second()
            frame()
        }
        assertEquals(startPosition(ArTracking.NORMAL, actionsEnabled = true), model.state.value)
    }

    @Test
    fun permissions_cameraAccessLostWhileTheArScreenIsOpen_sessionFails() {
        frame()
        model.onPaused()

        assertFalse(model.onCameraStarting(hasPermission = false))

        assertEquals(Failed(ArSessionError.CAMERA_PERMISSION_DENIED), model.state.value)
    }

    @Test
    fun arSessionSetup_startViewSnapshotStaysPrivate_snapshotDeletedOnExit() {
        val exits =
            mapOf<String, (ArSessionModel) -> Unit>(
                "close" to { it.close() },
                "restart" to { it.restart() },
                "failure" to { it.onFailed(ArSessionError.RUNTIME_FAILED) },
            )
        exits.forEach { (name, exit) ->
            val model = ArSessionModel()
            model.scan()
            assertFalse("$name: the session has not started", model.needsSnapshot)
            model.onFrame(1, AHEAD, ArTracking.NORMAL)
            assertFalse("$name: still at the start position", model.needsSnapshot)
            model.scan()
            assertTrue(model.needsSnapshot)
            model.onSnapshot(SNAPSHOT)
            // A change by the caller stays with the caller.
            model.startViewSnapshot()?.fill(0)
            assertArrayEquals(SNAPSHOT, model.startViewSnapshot())
            assertFalse("$name: one image is enough", model.needsSnapshot)

            exit(model)
            model.onSnapshot(SNAPSHOT)

            assertNull(name, model.startViewSnapshot())
        }
    }

    @Test
    fun arSessionSetup_exitBeforeTheSessionIsReady_closedSessionDoesNothing() {
        frame()
        model.skip()
        val last = model.state.value

        model.close()
        model.close()
        frame(ArTracking.EXCESSIVE_MOTION)
        model.onPaused()
        repeat(10) { second() }
        model.restart()
        model.skip()
        model.retry()

        assertEquals(last, model.state.value)
        assertNull(model.grid)
        assertNull(model.startViewSnapshot())
        assertFalse(model.onCameraStarting(hasPermission = true))
    }

    private fun frame(tracking: ArTracking = ArTracking.NORMAL) {
        time += 100
        model.onFrame(time, AHEAD, tracking)
    }

    /** Skip, a snapshot, and the centre of the screen along eight rows of the grid. */
    private fun completeScan() {
        frame()
        model.skip()
        model.onSnapshot(SNAPSHOT)
        repeat(8) { row ->
            val ends = if (row % 2 == 0) listOf(-1.95, 1.95) else listOf(1.95, -1.95)
            ends.forEach { x ->
                val target = Vector3(x, 0.5 * row - 0.75, -2.5)
                time += 100
                model.onFrame(time, AHEAD.copy(forward = target - AHEAD.position), ArTracking.NORMAL)
            }
        }
        assertEquals(Running(ArTracking.NORMAL, SceneSetupState.Completed), model.state.value)
    }

    private fun second() = model.onSecond()

    private fun startPosition(
        tracking: ArTracking,
        actionsEnabled: Boolean,
    ) = Running(tracking, SceneSetupState.StartPosition(actionsEnabled))

    private companion object {
        val SNAPSHOT = byteArrayOf(1)
        val AHEAD = CameraPose(Vector3(0.0, 1.5, 0.0), Vector3(0.0, 0.0, -1.0), Vector3(0.0, 1.0, 0.0))
    }
}
