package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.model.OpeningType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallHeightTest {
    private val phone = ScanPhone().start().closeRoom()
    private val scan = phone.scan

    @Test
    fun roomScan_wallHeightInGuidedCapture_defaultHeightAccepted() {
        assertEquals(WallHeight(2.5), phone.scanning.wallHeight)
        assertTrue(phone.scanning.canFinish)

        val imperial = ScanPhone(LengthUnits.IMPERIAL).start().closeRoom()
        imperial.scan.finish()
        val model = (imperial.scan.state.value as RoomScanState.Finished).model
        assertTrue(model.walls.all { it.heightMeters == 2.4384 })
    }

    @Test
    fun roomScan_wallHeightInGuidedCapture_metricHeightBoundaries() {
        listOf(1.5 to 1.5, 6.0 to 6.0, 1.496 to 1.5).forEach { (entered, height) ->
            scan.setWallHeight(entered)
            assertEquals(WallHeight(height), phone.scanning.wallHeight)
            assertTrue(phone.scanning.canFinish)
        }
        listOf(1.49, 6.01, 0.0, -2.0, Double.NaN, null).forEach {
            scan.setWallHeight(it)
            assertEquals("$it", HeightProblem.OUT_OF_RANGE, phone.scanning.wallHeight.problem)
            assertFalse(phone.scanning.canFinish)
        }
    }

    @Test
    fun roomScan_wallHeightInGuidedCapture_imperialHeightBoundaries() {
        val imperial = ScanPhone(LengthUnits.IMPERIAL).start().closeRoom()

        listOf(59 to null, 236 to null, 58 to HeightProblem.OUT_OF_RANGE, 237 to HeightProblem.OUT_OF_RANGE)
            .forEach { (inches, problem) ->
                imperial.scan.setWallHeight(inches * 0.0254)
                assertEquals("$inches in", problem, imperial.scanning.wallHeight.problem)
                assertEquals(inches * 0.0254, imperial.scanning.wallHeight.meters!!, 1e-9)
            }
    }

    @Test
    fun roomScan_wallHeightInGuidedCapture_heightLowerThanAnOpening() {
        assertNull(phone.save(phone.measure(OpeningType.DOOR, 1.0, 1.9, 0.0, 2.1)))

        scan.setWallHeight(2.0)
        assertEquals(HeightProblem.LOWER_THAN_OPENING, phone.scanning.wallHeight.problem)
        assertFalse(phone.scanning.canFinish)

        scan.setWallHeight(2.1)
        assertNull(phone.scanning.wallHeight.problem)
    }

    @Test
    fun roomScan_guidedCornerCapture_finishUnavailableWithInvalidHeight() {
        scan.setWallHeight(0.0)

        scan.finish()

        assertEquals(ScanStep.Outline, phone.scanning.step)
    }
}
