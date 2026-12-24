package com.roomplannerar.core.ar.session

import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.UnavailableException
import com.google.ar.core.TrackingState as ArCoreTrackingState

/** [state] and [reason] of the ARCore camera in a running session. */
internal fun trackingState(
    state: ArCoreTrackingState,
    reason: TrackingFailureReason,
): TrackingState =
    when (state) {
        ArCoreTrackingState.TRACKING -> {
            TrackingState.Tracking
        }

        ArCoreTrackingState.STOPPED -> {
            TrackingState.NotTracking
        }

        ArCoreTrackingState.PAUSED -> {
            TrackingState.Limited(
                when (reason) {
                    // ARCore gives no reason while it starts or finds the place again after a pause.
                    TrackingFailureReason.NONE -> TrackingLimitedReason.INITIALIZING

                    TrackingFailureReason.EXCESSIVE_MOTION -> TrackingLimitedReason.EXCESSIVE_MOTION

                    TrackingFailureReason.INSUFFICIENT_LIGHT -> TrackingLimitedReason.INSUFFICIENT_LIGHT

                    TrackingFailureReason.INSUFFICIENT_FEATURES -> TrackingLimitedReason.INSUFFICIENT_FEATURES

                    TrackingFailureReason.BAD_STATE,
                    TrackingFailureReason.CAMERA_UNAVAILABLE,
                    -> TrackingLimitedReason.UNKNOWN
                },
            )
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
