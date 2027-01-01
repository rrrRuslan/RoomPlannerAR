package com.roomplannerar.ar_bridge

import com.roomplannerar.core.ar.session.ArSession
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.session.ArSessionFactory
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.ar.session.ArTracking
import com.roomplannerar.core.ar.setup.GridHint
import com.roomplannerar.core.ar.setup.SceneSetupState
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The only AR session of the app: answers the session methods and sends every state to Dart with [send]. */
internal class ArSessionHandler(
    private val sessions: ArSessionFactory,
    private val scope: CoroutineScope,
    private val send: (Map<String, Any>) -> Unit,
) {
    private val _session = MutableStateFlow<ArSession?>(null)

    /** For the AR view. */
    val session: StateFlow<ArSession?> = _session.asStateFlow()

    private var states: Job? = null

    fun handle(
        method: String,
        result: MethodChannel.Result,
    ) {
        val session = _session.value
        when (method) {
            "startViewSnapshot" -> return result.success(session?.startViewSnapshot())
            "openSession" -> open()
            "closeSession" -> close()
            "scan" -> session?.scan()
            "skip" -> session?.skip()
            "confirm" -> session?.confirm()
            "restart" -> session?.restart()
            // TODO(KAN-32, task 6.4): the editor of android/core/ar.
            in EDITOR_METHODS -> return result.error("notSupported", "No editor on Android yet", null)
            else -> return result.notImplemented()
        }
        result.success(null)
    }

    /** Also the retry after a failure: every attempt is a new session, and its first state is "starting". */
    private fun open() {
        close()
        val session = sessions.open()
        _session.value = session
        states = scope.launch { session.state.collect { send(it.toWire()) } }
    }

    fun close() {
        states?.cancel()
        _session.value?.close()
        _session.value = null
    }

    private companion object {
        val EDITOR_METHODS = setOf("addModel", "confirmPlacement", "cancelPlacement", "done", "deleteSelected")
    }
}

/** Parsed by `lib/src/ar_session_state.dart`; shared examples: `test/fixtures/ar_session_states.json`. */
internal fun ArSessionState.toWire(): Map<String, Any> =
    when (this) {
        ArSessionState.Starting -> {
            mapOf("session" to "starting")
        }

        is ArSessionState.Running -> {
            mapOf("session" to "running", "tracking" to tracking.toWire(), "setup" to setup.toWire())
        }

        is ArSessionState.Failed -> {
            mapOf("session" to "failed", "error" to error.toWire())
        }
    }

private fun SceneSetupState.toWire(): Map<String, Any> =
    when (this) {
        is SceneSetupState.StartPosition -> {
            mapOf("step" to "startPosition", "actionsEnabled" to actionsEnabled)
        }

        SceneSetupState.Instruction -> {
            mapOf("step" to "instruction")
        }

        is SceneSetupState.Scanning -> {
            mapOf("step" to "scanning", "progressPercent" to progressPercent, "gridHint" to gridHint.toWire())
        }

        SceneSetupState.Completed -> {
            mapOf("step" to "completed")
        }

        SceneSetupState.ReadyForPlacement -> {
            mapOf("step" to "readyForPlacement")
        }
    }

private fun GridHint.toWire() =
    when (this) {
        GridHint.NONE -> "none"
        GridHint.LOOK_AT_SCANNED_AREA -> "lookAtScannedArea"
        GridHint.OFFER_RESTART -> "offerRestart"
    }

private fun ArTracking.toWire() =
    when (this) {
        ArTracking.NORMAL -> "normal"
        ArTracking.INITIALIZING -> "initializing"
        ArTracking.EXCESSIVE_MOTION -> "excessiveMotion"
        ArTracking.INSUFFICIENT_LIGHT -> "insufficientLight"
        ArTracking.INSUFFICIENT_FEATURES -> "insufficientFeatures"
    }

private fun ArSessionError.toWire() =
    when (this) {
        ArSessionError.CAMERA_UNAVAILABLE -> "cameraUnavailable"
        ArSessionError.CAMERA_PERMISSION_DENIED -> "cameraPermissionDenied"
        ArSessionError.AR_NOT_AVAILABLE -> "arNotAvailable"
        ArSessionError.RUNTIME_FAILED -> "runtimeFailed"
        ArSessionError.UNKNOWN -> "unknown"
    }
