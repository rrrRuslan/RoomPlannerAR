package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.model.FloorPoint
import com.roomplannerar.core.ar.model.ScanMode
import com.roomplannerar.core.ar.session.ArTracking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuidedCornersTest {
    private val phone = ScanPhone().start()
    private val scan = phone.scan
    private val scanning get() = phone.scanning

    @Test
    fun roomScan_guidedCornerCapture_closedOutline() {
        phone.markAll(0.0 to 0.0, 4.0 to 0.0, 4.0 to 3.0)
        assertLengths(4.0, 3.0)

        phone.look(0.15, 0.1)
        assertEquals(ScanStep.Corners(CornerReticle.CLOSES_OUTLINE), scanning.step)
        assertNull(scan.mark())

        assertEquals(ScanStep.Outline, scanning.step)
        assertEquals(3, scanning.cornerCount)
        // The closing wall goes to the first corner itself.
        assertLengths(4.0, 3.0, 5.0)
    }

    @Test
    fun roomScan_guidedCornerCapture_closesOnlyNearTheFirstCorner() {
        phone.markAll(0.0 to 0.0, 4.0 to 0.0, 4.0 to 3.0)

        phone.look(0.0, 0.21)
        assertEquals(ScanStep.Corners(CornerReticle.READY), scanning.step)
        phone.look(0.0, 0.19)
        assertEquals(ScanStep.Corners(CornerReticle.CLOSES_OUTLINE), scanning.step)
    }

    @Test
    fun roomScan_guidedCornerCapture_floorNotDetected() {
        phone.surfaces = listOf(UpwardSurface(-0.6, 2.0), UpwardSurface(-1.4, 0.1))
        phone.look(0.0, 0.0)
        assertEquals(ScanStep.Corners(CornerReticle.NO_FLOOR), scanning.step)
        assertEquals(MarkProblem.FLOOR_NOT_FOUND, scan.mark())
        assertEquals(0, scanning.cornerCount)

        phone.surfaces = listOf(UpwardSurface(ScanPhone.FLOOR, 1.0))
        assertNull(phone.mark(0.0, 0.0))
        assertEquals(1, scanning.cornerCount)
    }

    @Test
    fun roomScan_guidedCornerCapture_floorIsBelowTheTableAndAboveAReflection() {
        phone.surfaces =
            listOf(UpwardSurface(-0.75, 6.0), UpwardSurface(ScanPhone.FLOOR, 3.0), UpwardSurface(-2.5, 0.5))
        phone.markAll(0.0 to 0.0, 2.0 to 0.0)
        assertLengths(2.0)

        // With corners on it the floor does not jump to another level.
        phone.surfaces = listOf(UpwardSurface(-2.0, 9.0), UpwardSurface(-1.42, 3.0))
        phone.look(0.0, 0.0)
        assertEquals(-1.42, scan.floorHeight!!, 1e-9)
    }

    @Test
    fun roomScan_guidedCornerCapture_aimAboveTheFloorOrTooFar() {
        phone.look(4.0, 0.0, height = 1.5)
        assertEquals(ScanStep.Corners(CornerReticle.OFF_FLOOR), scanning.step)
        assertEquals(MarkProblem.NOT_ON_FLOOR, scan.mark())
        assertEquals(MarkProblem.NOT_ON_FLOOR, phone.mark(9.5, 1.0))
        assertEquals(0, scanning.cornerCount)
    }

    @Test
    fun roomScan_guidedCornerCapture_undoLastCorner() {
        phone.markAll(0.0 to 0.0, 4.0 to 0.0, 4.0 to 3.0, 0.0 to 3.0)

        scan.undo()

        assertEquals(3, scanning.cornerCount)
        assertLengths(4.0, 3.0)
        repeat(4) { scan.undo() }
        assertEquals(0, scanning.cornerCount)
    }

    @Test
    fun roomScan_guidedCornerCapture_undoOpensTheClosedOutline() {
        phone.closeRoom()

        scan.undo()
        assertEquals(4, scanning.cornerCount)
        assertLengths(4.0, 3.0, 4.0)
        assertTrue(scanning.step is ScanStep.Corners)
        assertFalse(scanning.canFinish)

        assertNull(phone.mark(0.0, 0.0))
        assertLengths(4.0, 3.0, 4.0, 3.0)
    }

    @Test
    fun roomScan_guidedCornerCapture_tooFewCorners() {
        phone.markAll(0.0 to 0.0, 4.0 to 0.0)

        assertEquals(MarkProblem.TOO_FEW_CORNERS, phone.mark(0.05, 0.0))

        assertEquals(2, scanning.cornerCount)
    }

    @Test
    fun roomScan_guidedCornerCapture_crossingWalls() {
        phone.markAll(0.0 to 0.0, 4.0 to 0.0, 4.0 to 3.0)
        // Over the first wall, along the last one, and with the end on the first one.
        listOf(2.0 to -1.0, 4.0 to 1.0, 2.0 to 0.0).forEach { (x, z) ->
            assertEquals(MarkProblem.WALLS_CROSS, phone.mark(x, z))
        }
        assertEquals(3, scanning.cornerCount)
        assertNull(phone.mark(2.0, 1.0))
    }

    @Test
    fun roomScan_guidedCornerCapture_crossingWallsWhileClosing() {
        // The wall from the last corner to the first one would cross the second wall.
        phone.markAll(0.0 to 0.0, 2.0 to -1.0, 2.0 to 2.0, 3.0 to 0.0)

        assertEquals(MarkProblem.WALLS_CROSS, phone.mark(0.0, 0.0))

        assertEquals(4, scanning.cornerCount)
        assertTrue(scanning.step is ScanStep.Corners)
    }

    @Test
    fun roomScan_guidedCornerCapture_wallTooShort() {
        phone.markAll(0.0 to 0.0)
        assertEquals(MarkProblem.WALL_TOO_SHORT, phone.mark(0.09, 0.0))
        assertEquals(1, scanning.cornerCount)

        assertNull(phone.mark(0.10, 0.0))
        assertEquals(2, scanning.cornerCount)
    }

    @Test
    fun roomScan_guidedCornerCapture_tapDoesNotMoveTheCorner() {
        val shaking = listOf(0.0, 0.01, -0.01, 0.01, -0.01, 0.03)
        shaking.forEach { phone.look(it, 0.0, afterMillis = 33) }
        assertEquals(0.005, scan.aim!!.x, 1e-6)

        // A moving phone is followed at once.
        phone.look(0.5, 0.0, afterMillis = 33)
        assertEquals(0.5, scan.aim!!.x, 1e-6)
    }

    @Test
    fun roomScan_guidedCornerCapture_cornersFollowTheCorrectionsUntilTheOutlineIsClosed() {
        phone.markAll(0.0 to 0.0, 4.0 to 0.0, 4.0 to 3.0)
        scan.plan.move(scan.plan.corners[1], FloorPoint(4.1, 0.0))
        phone.look(0.0, 0.0)
        assertEquals(4.1, scanning.wallLengthsMeters.first(), 1e-6)

        scan.mark()
        scan.plan.move(scan.plan.corners[1], FloorPoint(5.0, 0.0))
        phone.look(0.0, 0.0)
        assertEquals(4.1, scanning.wallLengthsMeters.first(), 1e-6)
    }

    @Test
    fun roomScan_guidedCornerCapture_wallMadeTooShortByACorrectionDoesNotClose() {
        phone.markAll(0.0 to 0.0, 4.0 to 0.0, 4.0 to 0.12, 4.0 to 3.0)
        scan.plan.move(scan.plan.corners[1], FloorPoint(4.0, 0.05))

        assertEquals(MarkProblem.WALL_TOO_SHORT, phone.mark(0.0, 0.0))

        assertTrue(scanning.step is ScanStep.Corners)
        // The user goes back to the wrong corner, and the outline closes.
        repeat(2) { scan.undo() }
        phone.markAll(4.0 to 3.0, 0.0 to 0.0)
        assertEquals(ScanStep.Outline, scanning.step)
    }

    @Test
    fun roomScan_guidedCornerCapture_wallsCrossedByACorrectionDoNotClose() {
        phone.markAll(0.0 to 0.0, 4.0 to 0.0, 4.0 to 3.0, 2.0 to 0.2, 0.0 to 3.0)
        scan.plan.move(scan.plan.corners[3], FloorPoint(2.0, -0.1))

        assertEquals(MarkProblem.WALLS_CROSS, phone.mark(0.0, 0.0))

        assertTrue(scanning.step is ScanStep.Corners)
        assertEquals(5, scanning.cornerCount)
    }

    @Test
    fun roomScan_guidedCornerCapture_finishUnavailableBeforeOutlineIsClosed() {
        phone.markAll(0.0 to 0.0, 4.0 to 0.0, 4.0 to 3.0)
        assertFalse(scanning.canFinish)

        scan.finish()

        assertEquals(3, scanning.cornerCount)
    }

    @Test
    fun roomScan_guidedCornerCapture_finishGivesTheRoomFromTheFirstCorner() {
        phone.position = phone.position.copy(x = 11.0)
        phone.markAll(10.0 to 1.0, 14.0 to 1.0, 14.0 to 4.0, 10.0 to 1.0)

        scan.finish()

        val model = (scan.state.value as RoomScanState.Finished).model
        assertEquals(ScanMode.GUIDED, model.scanMode)
        assertEquals(
            listOf(FloorPoint(0.0, 0.0), FloorPoint(4.0, 0.0), FloorPoint(4.0, 3.0)),
            model.walls.map { it.start.rounded() },
        )
        assertEquals(listOf(2.5, 2.5, 2.5), model.walls.map { it.heightMeters })
        assertTrue(model.objects.isEmpty())
    }

    @Test
    fun roomScan_guidedCornerCapture_noCornersWhileTrackingIsLimited() {
        phone.look(0.0, 0.0, tracking = ArTracking.EXCESSIVE_MOTION)

        assertEquals(ScanStep.Corners(CornerReticle.NO_FLOOR), scanning.step)
        assertEquals(MarkProblem.TRACKING_LIMITED, scan.mark())
    }

    private fun assertLengths(vararg meters: Double) =
        assertArrayEquals(meters, scanning.wallLengthsMeters.toDoubleArray(), 1e-6)
}
