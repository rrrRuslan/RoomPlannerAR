package com.roomplannerar.ar_bridge

import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.ar.session.ArSessionState.Failed
import com.roomplannerar.core.ar.session.ArSessionState.Running
import com.roomplannerar.core.ar.session.ArTracking
import com.roomplannerar.core.ar.session.FakeArSession
import com.roomplannerar.core.ar.setup.GridHint
import com.roomplannerar.core.ar.setup.SceneSetupState.Completed
import com.roomplannerar.core.ar.setup.SceneSetupState.Instruction
import com.roomplannerar.core.ar.setup.SceneSetupState.ReadyForPlacement
import com.roomplannerar.core.ar.setup.SceneSetupState.Scanning
import com.roomplannerar.core.ar.setup.SceneSetupState.StartPosition
import io.flutter.plugin.common.MethodChannel
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArSessionHandlerTest {
    private val opened = mutableListOf<FakeArSession>()
    private val sent = mutableListOf<Map<String, Any>>()
    private val handler =
        ArSessionHandler(
            sessions = { FakeArSession(snapshot = SNAPSHOT).also(opened::add) },
            scope = CoroutineScope(Dispatchers.Unconfined),
            send = sent::add,
        )

    @Test
    fun arSessionSetup_arSessionStartStates_everyStateReachesDart() {
        val expected = JSONObject(File("../test/fixtures/ar_session_states.json").readText()).toKotlin()
        val states =
            mapOf(
                "starting" to ArSessionState.Starting,
                "waitingForTracking" to Running(ArTracking.INITIALIZING, StartPosition(actionsEnabled = false)),
                "startPosition" to Running(ArTracking.NORMAL, StartPosition(actionsEnabled = true)),
                "instructionMovingTooFast" to Running(ArTracking.EXCESSIVE_MOTION, Instruction),
                "scanning" to Running(ArTracking.NORMAL, Scanning(25)),
                "scanningInTheDark" to Running(ArTracking.INSUFFICIENT_LIGHT, Scanning(40)),
                "offTheGrid" to Running(ArTracking.NORMAL, Scanning(40, GridHint.LOOK_AT_SCANNED_AREA)),
                "restartOffered" to Running(ArTracking.NORMAL, Scanning(40, GridHint.OFFER_RESTART)),
                "completedAtAWhiteWall" to Running(ArTracking.INSUFFICIENT_FEATURES, Completed),
                "readyForPlacement" to Running(ArTracking.NORMAL, ReadyForPlacement),
                "cameraUnavailable" to Failed(ArSessionError.CAMERA_UNAVAILABLE),
                "cameraPermissionDenied" to Failed(ArSessionError.CAMERA_PERMISSION_DENIED),
                "arNotAvailable" to Failed(ArSessionError.AR_NOT_AVAILABLE),
                "runtimeFailed" to Failed(ArSessionError.RUNTIME_FAILED),
                "unknown" to Failed(ArSessionError.UNKNOWN),
            )

        assertEquals(expected, states.mapValues { it.value.toWire() })
    }

    @Test
    fun arSessionSetup_startPositionStep_commandsReachTheSession() {
        call("scan")
        call("openSession")
        opened.single().emit(StartPosition(actionsEnabled = true))
        listOf("scan", "restart", "skip", "confirm").forEach(::call)

        assertEquals(listOf("scan", "restart", "skip", "confirm"), opened.single().commands)
        assertEquals("starting", sent.first()["session"])
        assertEquals(opened.single().state.value.toWire(), sent.last())
    }

    @Test
    fun arSessionSetup_arSessionFailure_retryIsANewSession() {
        call("openSession")
        opened.single().emit(Failed(ArSessionError.CAMERA_UNAVAILABLE))
        call("openSession")

        assertEquals(listOf(true, false), opened.map { it.isClosed })
        assertEquals(listOf("starting", "failed", "starting"), sent.map { it["session"] })
        assertEquals(opened.last(), handler.session.value)
    }

    @Test
    fun arSessionSetup_startViewSnapshotStaysPrivate_snapshotDeletedOnExit() {
        call("openSession")
        assertEquals(SNAPSHOT, call("startViewSnapshot"))

        call("closeSession")

        assertTrue(opened.single().isClosed)
        assertNull(call("startViewSnapshot"))
        assertNull(handler.session.value)
    }

    @Test
    fun arSessionSetup_startPositionStep_unknownMethodIsNotImplemented() {
        val result = mockk<MethodChannel.Result>(relaxed = true)

        handler.handle("futureMethod", result)

        verify(exactly = 1) { result.notImplemented() }
        assertFalse(opened.any())
    }

    @Test
    fun arPlacement_addAModelFromTheCatalog_noEditorOnAndroidYet() {
        call("openSession")
        for (method in listOf("addModel", "confirmPlacement", "cancelPlacement", "done", "deleteSelected")) {
            val result = mockk<MethodChannel.Result>(relaxed = true)

            handler.handle(method, result)

            verify(exactly = 1) { result.error("notSupported", any(), null) }
        }
    }

    private fun call(method: String): Any? {
        val answers = mutableListOf<Any?>()
        handler.handle(method, mockk { every { success(captureNullable(answers)) } returns Unit })
        return answers.single()
    }

    private companion object {
        val SNAPSHOT = byteArrayOf(1)
    }
}
