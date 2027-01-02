package com.roomplannerar.core.ar.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RoomModelTest {
    private val corners = listOf(FloorPoint(0.0, 0.0), FloorPoint(3.0, 4.0), FloorPoint(0.0, 4.0))
    private val walls =
        corners.indices.map { Wall(id(it), corners[it], corners[(it + 1) % corners.size], heightMeters = 2.5) }
    private val door =
        Opening(id(10), id(0), OpeningType.DOOR, offsetMeters = 1.0, widthMeters = 0.9, heightMeters = 2.0)
    private val bed = RoomObject(id(20), RoomObjectCategory.BED, corners[0], 0.0, 1.6, 2.0, 0.5)

    @Test
    fun roomScan_savedScanContent_wallLengthOnTheFloor() {
        assertEquals(5.0, walls[0].lengthMeters, 1e-9)
    }

    @Test
    fun roomScan_savedScanContent_guidedScanIsAClosedOutlineWithoutObjects() {
        assertEquals(1, RoomModel(ScanMode.GUIDED, walls, listOf(door)).openings.size)

        assertRejected { RoomModel(ScanMode.GUIDED, walls.take(2)) }
        assertRejected { RoomModel(ScanMode.GUIDED, listOf(walls[0], walls[2], walls[1])) }
        assertRejected { RoomModel(ScanMode.GUIDED, walls, objects = listOf(bed)) }
        assertRejected { RoomModel(ScanMode.GUIDED, walls, floorOutline = corners) }
    }

    @Test
    fun roomScan_savedScanContent_automaticScanNeedsOneWall() {
        assertEquals(1, RoomModel(ScanMode.AUTOMATIC, walls.take(1), objects = listOf(bed)).walls.size)

        assertRejected { RoomModel(ScanMode.AUTOMATIC, emptyList()) }
        assertRejected { RoomModel(ScanMode.AUTOMATIC, walls, floorOutline = corners.take(2)) }
    }

    @Test
    fun roomScan_savedScanContent_idsAreUniqueAndWallsOfOpeningsExist() {
        assertRejected { RoomModel(ScanMode.GUIDED, walls, listOf(door.copy(id = id(1)))) }
        assertRejected { RoomModel(ScanMode.GUIDED, walls, listOf(door.copy(wallId = id(9)))) }
        assertRejected { walls[0].copy(id = "w1") }
        assertRejected { walls[0].copy(id = walls[0].id.replace('0', 'A')) }
    }

    @Test
    fun roomScan_savedScanContent_sizesAndCoordinatesInTheLimitsOfTheSchema() {
        assertRejected { walls[0].copy(end = walls[0].start) }
        assertRejected { walls[0].copy(end = FloorPoint(100.1, 0.0)) }
        assertRejected { walls[0].copy(heightMeters = 0.0) }
        assertRejected { walls[0].copy(heightMeters = Double.NaN) }
        assertRejected { walls[0].copy(thicknessMeters = 0.0) }
        assertRejected { door.copy(offsetMeters = -0.1) }
        assertRejected { door.copy(heightMeters = 20.1) }
        assertRejected { door.copy(sillHeightMeters = Double.POSITIVE_INFINITY) }
        assertRejected { bed.copy(rotationRadians = 4.0) }
    }

    private fun assertRejected(create: () -> Any) {
        assertThrows(IllegalArgumentException::class.java) { create() }
    }

    private fun id(number: Int) = "00000000-0000-4000-8000-%012d".format(number)
}
