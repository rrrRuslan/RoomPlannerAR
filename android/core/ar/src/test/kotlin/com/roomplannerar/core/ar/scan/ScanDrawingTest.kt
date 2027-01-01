package com.roomplannerar.core.ar.scan

import com.google.ar.core.Pose
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.session.ArTracking
import com.roomplannerar.core.ar.setup.CameraPose
import com.roomplannerar.core.ar.setup.Vector3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanDrawingTest {
    private val phone = ScanPhone()
    private val drawing get() = checkNotNull(phone.scan.drawing(ABOVE))

    @Test
    fun roomScan_guidedCornerCapture_pointsInTheView() {
        val ahead =
            scanLens(
                Pose.IDENTITY,
                FloatArray(16).also {
                    it[0] = 2f
                    it[5] = 1f
                    it[8] = 0.5f
                },
            )

        // 45 degrees up is the top edge, and the lens is a little to the right.
        assertEquals(ScreenPoint(-0.5, 1.0), ahead.point(Vector3(0.0, 2.0, -2.0)))
        assertNull(ahead.point(Vector3(0.0, 2.1, -2.0)))
        assertNull(ahead.point(Vector3(0.0, 0.0, 2.0)))
    }

    @Test
    fun roomScan_guidedCornerCapture_linesAreCutAtTheEdgesOfTheView() {
        val ahead = ScanLens(CameraPose(ZERO, Vector3(0.0, 0.0, -1.0), Vector3(0.0, 1.0, 0.0)), 1.0, 1.0)

        assertLine(-1.0, 0.0, 1.0, 0.0, ahead.line(Vector3(-9.0, 0.0, -2.0), Vector3(9.0, 0.0, -2.0)))
        assertNull(ahead.line(Vector3(-9.0, 3.0, -2.0), Vector3(9.0, 3.0, -2.0)))
        assertNull(ahead.line(Vector3(0.0, 0.0, 1.0), Vector3(1.0, 0.0, 2.0)))
        // A wall that starts behind the user.
        assertLine(0.0, -1.0, 0.0, -0.5, ahead.line(Vector3(0.0, -1.0, 3.0), Vector3(0.0, -1.0, -2.0)))
    }

    @Test
    fun roomScan_guidedCornerCapture_wallsLengthsAndTheNextWallAreDrawn() {
        phone.start().markAll(0.0 to 0.0, 4.0 to 0.0)
        phone.look(4.0, 2.0)

        assertEquals(1, drawing.walls.size)
        assertNotNull(drawing.nextWall)
        assertNotNull(drawing.firstCorner)
        assertEquals(1, drawing.otherCorners.size)
        assertEquals(listOf(4.0, 2.0), drawing.lengths.map { Math.round(it.meters * 1e6) / 1e6 })
        assertEquals(1, (drawing.reticle as ScreenReticle.OnSurface).rings.size)
    }

    @Test
    fun roomScan_guidedCornerCapture_reticleSnapsToTheFirstCorner() {
        phone.start().markAll(0.0 to 0.0, 4.0 to 0.0, 4.0 to 3.0)
        phone.look(0.1, 0.1)

        val reticle = drawing.reticle as ScreenReticle.OnSurface
        assertEquals(2, reticle.rings.size)
        assertEquals(drawing.firstCorner, reticle.center)
        assertEquals(5.0, drawing.lengths.last().meters, 1e-6)
    }

    @Test
    fun roomScan_guidedCornerCapture_onlyTheSearchingReticleWithoutTracking() {
        assertNull(phone.scan.drawing(ABOVE))
        phone.start().markAll(0.0 to 0.0, 4.0 to 0.0)
        phone.look(0.0, 0.0, tracking = ArTracking.INITIALIZING)

        assertTrue(drawing.walls.isEmpty())
        assertEquals(ScreenReticle.Searching, drawing.reticle)
    }

    @Test
    fun roomScan_openingsInGuidedCapture_doorAdded_isShownOnTheWall() {
        phone.start().closeRoom()
        phone.look(1.0, 0.0)
        assertNull(drawing.reticle)
        assertEquals(4, drawing.walls.size)

        phone.scan.addOpening(OpeningType.DOOR)
        phone.mark(1.0, 0.0, 2.0)
        phone.look(1.9, 0.0, 0.5)
        assertEquals("The live rectangle", 4, drawing.openings.size)
        phone.scan.mark()
        assertEquals("The sheet", 4, drawing.openings.size)
        phone.scan.saveOpening(0.9, 2.0)
        assertEquals("The saved door", 4, drawing.openings.size)
    }

    private fun assertLine(
        fromX: Double,
        fromY: Double,
        toX: Double,
        toY: Double,
        line: ScreenLine?,
    ) {
        checkNotNull(line)
        assertEquals(fromX, line.from.x, 1e-9)
        assertEquals(fromY, line.from.y, 1e-9)
        assertEquals(toX, line.to.x, 1e-9)
        assertEquals(toY, line.to.y, 1e-9)
    }

    private companion object {
        val ZERO = Vector3(0.0, 0.0, 0.0)

        /** 4 m above the floor, looks down a little askew, so that walls do not hide behind their tops. */
        val ABOVE =
            ScanLens(CameraPose(Vector3(2.0, 4.0, 1.5), Vector3(0.0, -1.0, 0.0), Vector3(0.0, 0.0, -1.0)), 1.0, 1.0)
    }
}
