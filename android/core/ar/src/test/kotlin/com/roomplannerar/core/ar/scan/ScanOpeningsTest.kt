package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.model.RoomModelJson
import com.roomplannerar.core.ar.setup.Vector3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Robolectric is for `org.json` in the last test. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScanOpeningsTest {
    private val phone = ScanPhone().start()
    private val scan = phone.scan
    private val scanning get() = phone.scanning

    @Test
    fun roomScan_openingsInGuidedCapture_doorAdded() {
        phone.closeRoom()

        // The user marks the top first and the bottom a little over the floor.
        val door = phone.measure(OpeningType.DOOR, 1.902, 1.0, 2.104, 0.1)
        assertEquals(listOf(0.9, 2.1, 0.0), door.sizes())
        assertEquals(1.451, door.offsetMeters, 1e-6)
        assertEquals(0, door.wallIndex)
        assertTrue(scanning.openings.isEmpty())

        assertNull(scan.saveOpening(0.85, 2.0))
        assertEquals(ScanStep.Outline, scanning.step)
        assertEquals(listOf(0.85, 2.0, 0.0), scanning.openings.single().sizes())
    }

    @Test
    fun roomScan_openingsInGuidedCapture_windowHasASill() {
        phone.closeRoom()

        val window = phone.measure(OpeningType.WINDOW, 1.0, 2.2, 0.9, 2.3)

        assertEquals(listOf(1.2, 1.4, 0.9), window.sizes())
    }

    @Test
    fun roomScan_openingsInGuidedCapture_openingBeforeOutlineIsClosed() {
        phone.markAll(0.0 to 0.0, 4.0 to 0.0, 4.0 to 3.0)

        scan.addOpening(OpeningType.DOOR)

        assertTrue(scanning.step is ScanStep.Corners)
    }

    @Test
    fun roomScan_openingsInGuidedCapture_openingDeleted() {
        phone.closeRoom()
        phone.save(phone.measure(OpeningType.WINDOW, 1.0, 2.0, 1.0, 2.0))
        val id = scanning.openings.single().id

        scan.editOpening(id)
        assertEquals(ScanStep.EditingOpening(scanning.openings.single(), isNew = false), scanning.step)
        scan.deleteOpening(id)
        assertEquals(ScanStep.Outline, scanning.step)
        scan.finish()

        assertTrue((scan.state.value as RoomScanState.Finished).model.openings.isEmpty())
    }

    @Test
    fun roomScan_openingsInGuidedCapture_openingDoesNotFitTheWall() {
        phone.markAll(0.0 to 0.0, 1.0 to 0.0, 1.0 to 3.0, 0.0 to 3.0, 0.0 to 0.0)
        phone.position = Vector3(0.5, 0.0, 1.5)
        phone.measure(OpeningType.WINDOW, 0.2, 0.8, 1.0, 2.0)

        assertEquals(OpeningProblem.DOES_NOT_FIT_WALL, scan.saveOpening(1.01, 1.0, 1.0))
        assertTrue(scanning.step is ScanStep.EditingOpening)
        assertTrue(scanning.openings.isEmpty())

        // As wide as the wall: it moves to fit.
        assertNull(scan.saveOpening(1.0, 1.0, 1.0))
        assertEquals(0.5, scanning.openings.single().offsetMeters, 1e-6)
    }

    @Test
    fun roomScan_openingsInGuidedCapture_openingIsMeasuredInsideTheWall() {
        phone.closeRoom()
        scan.addOpening(OpeningType.WINDOW)
        assertNull(phone.mark(3.5, 0.0, 1.0))

        // Past the corner of the room and below the floor the second point stays on the same wall.
        phone.position = Vector3(3.9, 0.0, 1.0)
        assertNull(phone.mark(4.5, 0.0, -0.5))

        val window = (scanning.step as ScanStep.EditingOpening).opening
        assertEquals(listOf(0.5, 1.0, 0.0), window.sizes())
        assertEquals(3.75, window.offsetMeters, 1e-6)
    }

    @Test
    fun roomScan_openingsInGuidedCapture_overlappingOpenings() {
        phone.closeRoom()
        assertNull(phone.save(phone.measure(OpeningType.DOOR, 1.0, 1.9, 0.0, 2.0)))

        assertEquals(OpeningProblem.OVERLAPS, phone.save(phone.measure(OpeningType.WINDOW, 1.8, 2.5, 1.0, 2.0)))
        assertEquals(1, scanning.openings.size)
        scan.cancelOpening()

        // Next to the door and over it.
        assertNull(phone.save(phone.measure(OpeningType.WINDOW, 1.9, 2.5, 1.0, 2.0)))
        assertNull(phone.save(phone.measure(OpeningType.WINDOW, 1.0, 1.9, 2.0, 2.4)))
        // A saved opening does not overlap itself.
        scan.editOpening(scanning.openings.first().id)
        assertNull(scan.saveOpening(0.8, 2.0))
        assertEquals(3, scanning.openings.size)
    }

    @Test
    fun roomScan_openingsInGuidedCapture_openingHigherThanTheWalls() {
        phone.closeRoom()
        val window = phone.measure(OpeningType.WINDOW, 1.0, 2.0, 1.0, 2.6)

        assertEquals(OpeningProblem.TALLER_THAN_WALLS, phone.save(window))
        assertEquals(OpeningProblem.WRONG_SIZE, scan.saveOpening(0.0, 1.0, 1.0))
        assertEquals(OpeningProblem.WRONG_SIZE, scan.saveOpening(1.0, Double.NaN, 1.0))
        assertNull(scan.saveOpening(1.0, 1.5, 1.0))
    }

    @Test
    fun roomScan_openingsInGuidedCapture_marksOnlyOnTheNearestWall() {
        phone.closeRoom()
        scan.addOpening(OpeningType.DOOR)

        phone.look(4.0, 1.5, height = 1.0)
        assertEquals(1, scan.wallAim!!.wallIndex)
        assertEquals(1.5, scan.wallAim!!.aim.offset, 1e-6)

        // Over the highest possible wall.
        assertEquals(MarkProblem.NOT_ON_WALL, phone.mark(1.0, 0.0, 7.0))
        assertNull(phone.mark(1.0, 0.0, 1.0))
        assertEquals(MarkProblem.OPENING_TOO_SMALL, phone.mark(1.05, 0.0, 1.0))
        scan.undo()
        assertEquals(
            ScanStep.MarkingOpening(OpeningType.DOOR, isFirstCornerMarked = false, isOnWall = true),
            scanning.step,
        )
        scan.cancelOpening()
        assertEquals(ScanStep.Outline, scanning.step)
    }

    @Test
    fun roomScan_openingsInGuidedCapture_undoRemovesOpeningsOfTheRemovedWall() {
        phone.closeRoom()
        phone.save(phone.measure(OpeningType.DOOR, 1.0, 1.9, 0.0, 2.0))
        scan.addOpening(OpeningType.WINDOW)
        phone.markAllOnLastWall()

        assertEquals(1, scan.undo())
        assertEquals(1, scanning.openings.size)
        assertEquals(0, scan.undo())
        assertEquals(0, scan.undo())
        assertEquals(1, scan.undo())
        assertEquals(1, scanning.cornerCount)
    }

    @Test
    fun roomScan_savedScanContent_guidedScanIsSavedAndReadBack() {
        phone.closeRoom()
        phone.save(phone.measure(OpeningType.DOOR, 1.0, 1.9, 0.0, 2.1))
        phone.save(phone.measure(OpeningType.WINDOW, 2.5, 3.5, 0.9, 2.0))
        scan.finish()

        val model = (scan.state.value as RoomScanState.Finished).model

        assertEquals(listOf(OpeningType.DOOR, OpeningType.WINDOW), model.openings.map { it.type })
        assertTrue(model.openings.all { it.wallId == model.walls.first().id })
        assertEquals(model, RoomModelJson.read(RoomModelJson.write(model).inputStream()))
    }

    /** A window on the wall x = 0. */
    private fun ScanPhone.markAllOnLastWall() {
        assertNull(mark(0.0, 1.0, 1.0))
        assertNull(mark(0.0, 2.0, 2.0))
        assertNull(save((scanning.step as ScanStep.EditingOpening).opening))
    }

    private fun ScanOpening.sizes() = listOf(widthMeters, heightMeters, sillHeightMeters)
}
