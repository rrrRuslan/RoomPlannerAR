package com.roomplannerar.core.ar.session

import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.UnavailableException
import com.google.ar.core.TrackingState as ArCoreTrackingState

/** [state] and [reason] of the ARCore camera in a running session. */
internal fun arTracking(
    state: ArCoreTrackingState,
    reason: TrackingFailureReason,
): ArTracking =
    if (state == ArCoreTrackingState.TRACKING) {
        ArTracking.NORMAL
    } else {
        when (reason) {
            TrackingFailureReason.EXCESSIVE_MOTION -> ArTracking.EXCESSIVE_MOTION

            TrackingFailureReason.INSUFFICIENT_LIGHT -> ArTracking.INSUFFICIENT_LIGHT

            TrackingFailureReason.INSUFFICIENT_FEATURES -> ArTracking.INSUFFICIENT_FEATURES

            // ARCore gives no reason while it starts or finds the place again. The other two have no hint of their
            // own; without camera images the session fails after a while.
            TrackingFailureReason.NONE,
            TrackingFailureReason.BAD_STATE,
            TrackingFailureReason.CAMERA_UNAVAILABLE,
            -> ArTracking.INITIALIZING
        }
    }

/** [wasRunning] tells a session that stopped by itself from one that did not start. */
internal fun Exception.toArSessionError(wasRunning: Boolean): ArSessionError =
    when {
        // ARCore throws it without the camera permission, also when the user takes the permission back.
        this is SecurityException -> ArSessionError.CAMERA_PERMISSION_DENIED

        wasRunning -> ArSessionError.RUNTIME_FAILED

        this is CameraNotAvailableException -> ArSessionError.CAMERA_UNAVAILABLE

        this is UnavailableException -> ArSessionError.AR_NOT_AVAILABLE

        else -> ArSessionError.UNKNOWN
    }
