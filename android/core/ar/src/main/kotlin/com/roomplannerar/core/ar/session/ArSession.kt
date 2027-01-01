package com.roomplannerar.core.ar.session

import com.roomplannerar.core.ar.placement.ArPlacement
import com.roomplannerar.core.ar.setup.SceneSetupState
import kotlinx.coroutines.flow.StateFlow

/** Opens the AR session of a new design; inject it into the ViewModel of the AR screen. */
fun interface ArSessionFactory {
    /**
     * Check the capability profile and the camera permission first: the session never asks for the permission and
     * without it is [ArSessionError.CAMERA_PERMISSION_DENIED]. A failed start is a state, not an exception.
     */
    fun open(): ArSession
}

/**
 * The AR session of one design screen, without ARCore types. The same contract as `ArSession` of the Flutter plugin
 * `ar_bridge`; in tests use `FakeArSession` from the test fixtures of this module.
 *
 * Keep it in the ViewModel and show its camera with `ArSessionView`. The step and the progress survive the
 * background, but not a recreated activity: that returns to the start position with 0 %. Call everything on the main
 * thread. Commands that do not fit the current step do nothing.
 */
interface ArSession {
    /** Starts as [ArSessionState.Starting]. */
    val state: StateFlow<ArSessionState>

    /** The models of the design; works from [SceneSetupState.ReadyForPlacement]. */
    val placement: ArPlacement

    /** The instruction for 5 seconds of normal tracking, then the grid. */
    fun scan()

    /** The grid at once. */
    fun skip()

    /** OK after "Success". */
    fun confirm()

    /** From the instruction or the scan back to the start position with 0 %. The editor has no restart. */
    fun restart()

    /** After [ArSessionState.Failed]: a new session from the start position, without the placed models. */
    fun retry()

    /**
     * JPEG of what the camera saw when the user left the start position, or null; ready with the next camera
     * image. It lives only in memory and is gone after [restart], a failure and [close]: never write it to a file, a
     * log or a report.
     */
    fun startViewSnapshot(): ByteArray?

    /** On every exit from the screen: deletes the snapshot, the session cannot be used again. Safe to call twice. */
    fun close()
}

sealed interface ArSessionState {
    /** Until the camera gives its first image. */
    data object Starting : ArSessionState

    /** When [tracking] is not [ArTracking.NORMAL], show its hint instead of the card of the [setup] step. */
    data class Running(
        val tracking: ArTracking,
        val setup: SceneSetupState,
    ) : ArSessionState

    /** Only [ArSession.retry] and [ArSession.close] work now. */
    data class Failed(
        val error: ArSessionError,
    ) : ArSessionState
}

/**
 * Why a session did not start or stopped. Codes follow the `ar_session_failed` analytics `error_code` where they
 * exist.
 */
enum class ArSessionError {
    /** Another app holds the camera. */
    CAMERA_UNAVAILABLE,
    CAMERA_PERMISSION_DENIED,
    AR_NOT_AVAILABLE,

    /** A running session stopped (`ar_session_runtime_failed`); all the others did not start. */
    RUNTIME_FAILED,
    UNKNOWN,
}

/** Motion tracking; every value except [NORMAL] is a reason for a tracking hint. */
enum class ArTracking {
    NORMAL,

    /** Starts, or finds the place again after the background. */
    INITIALIZING,
    EXCESSIVE_MOTION,
    INSUFFICIENT_LIGHT,
    INSUFFICIENT_FEATURES,
}
