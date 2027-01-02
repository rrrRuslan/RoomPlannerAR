package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.session.ArTracking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoomScanStatesTest {
    private val phone = ScanPhone()
    private val scan = phone.scan

    @Test
    fun roomScan_scanSessionStartStates_sessionStarts() {
        phone.look(0.0, 0.0, afterMillis = 0)
        assertEquals(RoomScanState.Starting, scan.state.value)

        phone.look(0.0, 0.0, tracking = ArTracking.INITIALIZING)
        assertEquals(RoomScanState.Tips, scan.state.value)
    }

    @Test
    fun roomScan_scanSessionStartStates_cameraIsBusy() {
        fail(ArSessionError.CAMERA_UNAVAILABLE)
        assertEquals(RoomScanState.Failed(ArSessionError.CAMERA_UNAVAILABLE), scan.state.value)

        scan.retry()
        assertEquals(RoomScanState.Starting, scan.state.value)
        phone.look(0.0, 0.0)
        assertEquals(RoomScanState.Tips, scan.state.value)
    }

    @Test
    fun roomScan_preScanTips_startScanning() {
        phone.look(0.0, 0.0)
        assertNull(scan.mark())
        assertEquals(RoomScanState.Tips, scan.state.value)

        scan.start()
        assertEquals(RoomScanState.Scanning(), scan.state.value)
        phone.look(0.0, 0.0)
        assertEquals(ScanStep.Corners(CornerReticle.READY), phone.scanning.step)
    }

    @Test
    fun roomScan_scanningGuidanceHints_lowLight() {
        phone.start()
        listOf(
            ArTracking.INSUFFICIENT_LIGHT to ScanHint.LOW_LIGHT,
            ArTracking.EXCESSIVE_MOTION to ScanHint.FAST_MOTION,
            ArTracking.INSUFFICIENT_FEATURES to ScanHint.FEW_DETAILS,
            ArTracking.INITIALIZING to ScanHint.MOVE_SLOWLY,
        ).forEach { (tracking, hint) ->
            phone.look(0.0, 0.0, tracking = tracking)
            assertEquals(hint, phone.scanning.hint)
        }
    }

    @Test
    fun roomScan_scanningGuidanceHints_tooClose() {
        phone.start()
        phone.position = phone.position.copy(y = -1.2)
        phone.surfaces = listOf(UpwardSurface(ScanPhone.FLOOR, 4.0))
        phone.look(1.0, 1.1)
        assertEquals("The floor is not found from so low", ScanHint.NONE, phone.scanning.hint)

        phone.position = phone.position.copy(y = 0.0)
        phone.look(1.0, 1.1)
        phone.position = phone.position.copy(y = -1.2)
        phone.look(1.0, 1.1)
        assertEquals(ScanHint.TOO_CLOSE, phone.scanning.hint)
    }

    @Test
    fun roomScan_scanningGuidanceHints_conditionResolved() {
        phone.start().markAll(0.0 to 0.0)
        phone.look(2.0, 0.0, tracking = ArTracking.EXCESSIVE_MOTION)

        phone.look(2.0, 0.0, afterMillis = 900)
        assertEquals("Visible for a second", ScanHint.FAST_MOTION, phone.scanning.hint)
        phone.look(2.0, 0.0, afterMillis = 100)
        assertEquals(ScanHint.NONE, phone.scanning.hint)
        assertEquals(1, phone.scanning.cornerCount)
    }

    @Test
    fun roomScan_scanInterruption_appSentToBackground() {
        phone.start().markAll(0.0 to 0.0, 4.0 to 0.0, 4.0 to 3.0)

        scan.onPaused()
        phone.look(0.0, 0.0)
        assertEquals(RoomScanState.Interrupted, scan.state.value)

        scan.restart()
        assertEquals(0, phone.scanning.cornerCount)
    }

    @Test
    fun roomScan_scanInterruption_trackingLost() {
        phone.start().markAll(0.0 to 0.0)
        phone.look(0.0, 0.0, tracking = ArTracking.INSUFFICIENT_LIGHT)
        phone.look(0.0, 0.0, tracking = ArTracking.INITIALIZING, afterMillis = 14_999)
        assertEquals(1, phone.scanning.cornerCount)

        // It counts again from the start after the tracking comes back.
        phone.look(0.0, 0.0)
        phone.look(0.0, 0.0, tracking = ArTracking.INITIALIZING)
        phone.look(0.0, 0.0, tracking = ArTracking.INITIALIZING, afterMillis = 14_999)
        assertEquals(1, phone.scanning.cornerCount)

        phone.look(0.0, 0.0, tracking = ArTracking.INITIALIZING, afterMillis = 1)
        assertEquals(RoomScanState.Interrupted, scan.state.value)
    }

    @Test
    fun roomScan_scanInterruption_closedOutlineDoesNotNeedTheTracking() {
        phone.start().closeRoom()
        repeat(3) { phone.look(0.0, 0.0, tracking = ArTracking.INITIALIZING, afterMillis = 10_000) }
        assertEquals(ScanStep.Outline, phone.scanning.step)
        assertEquals(ScanHint.NONE, phone.scanning.hint)

        scan.addOpening(OpeningType.DOOR)
        phone.look(0.0, 0.0, tracking = ArTracking.INITIALIZING)
        phone.look(0.0, 0.0, tracking = ArTracking.INITIALIZING, afterMillis = 15_000)
        assertEquals(RoomScanState.Interrupted, scan.state.value)
    }

    @Test
    fun roomScan_scanInterruption_sessionStopped() {
        phone.start().markAll(0.0 to 0.0)

        fail(ArSessionError.RUNTIME_FAILED)
        assertEquals(RoomScanState.Interrupted, scan.state.value)

        scan.restart()
        assertEquals(RoomScanState.Starting, scan.state.value)
        phone.look(0.0, 0.0)
        assertEquals("Without the tips", 0, phone.scanning.cornerCount)
    }

    @Test
    fun roomScan_scanInterruption_recreatedActivityHasOtherCoordinates() {
        phone.start().markAll(0.0 to 0.0)

        scan.onWorldCreated()

        assertEquals(RoomScanState.Interrupted, scan.state.value)
    }

    @Test
    fun roomScan_unsavedResultAcrossBackgrounding_resultStays() {
        phone.start().closeRoom()
        scan.finish()
        val finished = scan.state.value

        // The preview takes the camera away.
        scan.onPaused()
        scan.onWorldCreated()
        assertEquals(finished, scan.state.value)
    }

    @Test
    fun roomScan_restartScan_restartFromPreview() {
        phone.start().closeRoom()
        scan.setWallHeight(3.0)
        scan.finish()
        scan.onPaused()

        scan.restart()
        assertEquals(RoomScanState.Starting, scan.state.value)
        scan.onWorldCreated()
        phone.time = 0
        phone.look(0.0, 0.0)

        assertEquals(RoomScanState.Scanning(ScanStep.Corners(CornerReticle.READY)), scan.state.value)
    }

    @Test
    fun roomScan_cancelScanning_closedScanDoesNotBecomeAnInterruption() {
        phone.start().markAll(0.0 to 0.0)
        val last = scan.state.value

        scan.close()
        scan.onPaused()
        scan.restart()
        phone.look(0.0, 0.0)

        assertEquals(last, scan.state.value)
    }

    private fun fail(error: ArSessionError) {
        scan.session.onFailed(error)
        scan.onSession(scan.session.state.value)
    }
}
