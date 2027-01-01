package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.model.OpeningType
import org.junit.Assert.assertEquals
import org.junit.Test

/** The screens rely on these steps of the fake. */
class FakeRoomScanTest {
    @Test
    fun roomScan_openingsInGuidedCapture_fakeMovesLikeTheRealScan() {
        val scan = FakeRoomScan(RoomScanState.Tips)
        scan.start()
        assertEquals(RoomScanState.Scanning(), scan.state.value)

        val door = ScanOpening("door", 0, OpeningType.DOOR, 1.0, 0.9, 2.1)
        scan.emit(RoomScanState.Scanning(step = ScanStep.EditingOpening(door, isNew = true), cornerCount = 4))
        scan.openingProblem = OpeningProblem.OVERLAPS
        assertEquals(OpeningProblem.OVERLAPS, scan.saveOpening(0.8, 2.0))
        scan.openingProblem = null
        assertEquals(null, scan.saveOpening(0.8, 2.0))
        assertEquals(listOf(door.copy(widthMeters = 0.8, heightMeters = 2.0)), scanning(scan).openings)

        scan.deleteOpening("door")
        assertEquals(ScanStep.Outline, scanning(scan).step)
        scan.finish()
        assertEquals(RoomScanState.ProcessingFailed, scan.state.value)
        assertEquals(
            listOf("start", "saveOpening", "saveOpening", "deleteOpening", "finish"),
            scan.commands,
        )
    }

    private fun scanning(scan: FakeRoomScan) = scan.state.value as RoomScanState.Scanning
}
