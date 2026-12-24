package com.roomplannerar.core.ar.session

import kotlinx.coroutines.flow.StateFlow

/**
 * One AR session (camera + motion tracking). Platform-neutral API of `core:ar`: screens and the Flutter plugin
 * depend on this interface, never on ARCore types.
 *
 * No implementation yet: SceneView creates the ARCore session itself, so the implementation and its Hilt binding
 * arrive together with the AR view (`add-ar-session-setup`, KAN-85). AR does not run on the emulator: the real
 * implementation is verified on a physical device.
 */
interface ArSession {
    /** Lifecycle of the session; starts as [ArSessionState.Idle]. */
    val state: StateFlow<ArSessionState>

    /** Motion tracking quality; [TrackingState.NotTracking] while the session is not running. */
    val trackingState: StateFlow<TrackingState>

    /** Starts or resumes the session. Failures are reported through [state] as [ArSessionState.Failed]. */
    fun start()

    /** Pauses the session and releases the camera; [start] resumes it. */
    fun pause()

    /** Releases the session for good. A closed session cannot be started again. */
    fun close()
}

sealed interface ArSessionState {
    data object Idle : ArSessionState

    data object Starting : ArSessionState

    data object Running : ArSessionState

    data object Paused : ArSessionState

    data object Closed : ArSessionState

    data class Failed(
        val error: ArSessionError,
    ) : ArSessionState
}

/**
 * Why a session did not start or stopped. Codes follow the `ar_session_failed` analytics `error_code` where they
 * exist.
 */
enum class ArSessionError {
    CAMERA_UNAVAILABLE,
    CAMERA_PERMISSION_DENIED,
    AR_NOT_AVAILABLE,

    /** A running session stopped with an error (`ar_session_runtime_failed`). */
    RUNTIME_FAILED,
    UNKNOWN,
}

sealed interface TrackingState {
    /** Tracking is established: actions that need tracking (e.g. Scan, Skip, placement) may be enabled. */
    val isTracking: Boolean get() = this == Tracking

    data object Tracking : TrackingState

    /** The session runs but tracking is lost or degraded; [reason] drives the tracking guidance hints. */
    data class Limited(
        val reason: TrackingLimitedReason,
    ) : TrackingState

    data object NotTracking : TrackingState
}

enum class TrackingLimitedReason {
    INITIALIZING,
    EXCESSIVE_MOTION,
    INSUFFICIENT_LIGHT,
    INSUFFICIENT_FEATURES,
    UNKNOWN,
}
