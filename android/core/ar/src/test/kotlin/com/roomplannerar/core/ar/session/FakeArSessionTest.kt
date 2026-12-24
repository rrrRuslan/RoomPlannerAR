package com.roomplannerar.core.ar.session

import com.roomplannerar.core.ar.setup.SceneSetupState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeArSessionTest {
    @Test
    fun arSessionSetup_readyForPlacementState_fakeWalksToTheEditor() {
        val session = FakeArSession(snapshot = byteArrayOf(1))
        session.scan()
        assertEquals("not running yet", ArSessionState.Starting, session.state.value)

        session.emit(SceneSetupState.StartPosition(actionsEnabled = true))
        session.scan()
        session.assertStep(SceneSetupState.Instruction)
        assertNotNull(session.startViewSnapshot())
        session.restart()
        session.assertStep(SceneSetupState.StartPosition(actionsEnabled = true))
        assertNull(session.startViewSnapshot())
        session.skip()
        session.assertStep(SceneSetupState.Scanning())
        session.emit(SceneSetupState.Completed)
        session.confirm()
        session.assertStep(SceneSetupState.ReadyForPlacement)
        assertEquals(listOf("scan", "scan", "restart", "skip", "confirm"), session.commands)
    }

    @Test
    fun arSessionSetup_limitedTrackingInTheEditor_fakeHasNoRestartInTheEditor() {
        listOf(SceneSetupState.Completed, SceneSetupState.ReadyForPlacement).forEach { step ->
            val session = FakeArSession(snapshot = byteArrayOf(1))
            session.emit(step)

            session.restart()

            session.assertStep(step)
            assertNotNull(session.startViewSnapshot())
        }
    }

    @Test
    fun arSessionSetup_arSessionFailure_fakeRetriesAndCloses() {
        val session = FakeArSession(ArSessionState.Failed(ArSessionError.CAMERA_UNAVAILABLE))
        session.retry()
        assertEquals(ArSessionState.Starting, session.state.value)

        session.close()
        session.emit(ArSessionState.Failed(ArSessionError.UNKNOWN))
        assertTrue(session.isClosed)
        assertEquals(ArSessionState.Starting, session.state.value)
    }

    private fun FakeArSession.assertStep(step: SceneSetupState) =
        assertEquals(ArSessionState.Running(ArTracking.NORMAL, step), state.value)
}
