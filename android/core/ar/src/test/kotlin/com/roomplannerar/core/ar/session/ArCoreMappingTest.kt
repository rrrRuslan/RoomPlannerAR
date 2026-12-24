package com.roomplannerar.core.ar.session

import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.FatalException
import com.google.ar.core.exceptions.UnavailableApkTooOldException
import org.junit.Assert.assertEquals
import org.junit.Test
import com.google.ar.core.TrackingState as ArCoreTrackingState

class ArCoreMappingTest {
    @Test
    fun arSessionSetup_trackingGuidanceHints_everyArCoreReasonHasAHint() {
        val reasons =
            TrackingFailureReason.entries.associateWith { trackingState(ArCoreTrackingState.PAUSED, it) }

        assertEquals(
            mapOf(
                TrackingFailureReason.NONE to TrackingLimitedReason.INITIALIZING,
                TrackingFailureReason.BAD_STATE to TrackingLimitedReason.UNKNOWN,
                TrackingFailureReason.INSUFFICIENT_LIGHT to TrackingLimitedReason.INSUFFICIENT_LIGHT,
                TrackingFailureReason.EXCESSIVE_MOTION to TrackingLimitedReason.EXCESSIVE_MOTION,
                TrackingFailureReason.INSUFFICIENT_FEATURES to TrackingLimitedReason.INSUFFICIENT_FEATURES,
                TrackingFailureReason.CAMERA_UNAVAILABLE to TrackingLimitedReason.UNKNOWN,
            ).mapValues { TrackingState.Limited(it.value) },
            reasons,
        )
    }

    @Test
    fun arSessionSetup_trackingGuidanceHints_hintDisappearsAfterRecovery() {
        assertEquals(
            TrackingState.Tracking,
            trackingState(ArCoreTrackingState.TRACKING, TrackingFailureReason.NONE),
        )
    }

    @Test
    fun arSessionSetup_arSessionStartStates_cameraIsBusy() {
        assertEquals(
            ArSessionError.CAMERA_UNAVAILABLE,
            CameraNotAvailableException().toArSessionError(wasRunning = false),
        )
        assertEquals(
            ArSessionError.AR_NOT_AVAILABLE,
            UnavailableApkTooOldException().toArSessionError(wasRunning = false),
        )
        assertEquals(ArSessionError.UNKNOWN, FatalException().toArSessionError(wasRunning = false))
    }

    @Test
    fun arSessionSetup_arSessionFailure_runningSessionFailsWithTheRuntimeCode() {
        listOf(FatalException(), CameraNotAvailableException()).forEach {
            assertEquals(ArSessionError.RUNTIME_FAILED, it.toArSessionError(wasRunning = true))
        }
    }

    @Test
    fun permissions_cameraAccessLostWhileTheArScreenIsOpen_isReportedAsPermissionDenied() {
        listOf(true, false).forEach {
            assertEquals(ArSessionError.CAMERA_PERMISSION_DENIED, SecurityException().toArSessionError(it))
        }
    }
}
