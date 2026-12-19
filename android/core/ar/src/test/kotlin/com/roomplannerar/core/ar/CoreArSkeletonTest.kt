package com.roomplannerar.core.ar

import app.cash.turbine.test
import com.roomplannerar.core.ar.availability.ArAvailability
import com.roomplannerar.core.ar.model.FloorPoint
import com.roomplannerar.core.ar.model.Opening
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.model.RoomModel
import com.roomplannerar.core.ar.model.Wall
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.ar.session.TrackingLimitedReason
import com.roomplannerar.core.ar.session.TrackingState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreArSkeletonTest {
    @Test
    fun skeleton_coreAr_sessionStartAndPause_exposeStateAndTrackingAsFlow() =
        runTest {
            val session = FakeArSession()

            session.state.test {
                assertEquals(ArSessionState.Idle, awaitItem())
                session.start()
                assertEquals(ArSessionState.Running, expectMostRecentItem())

                session.trackingState.test {
                    assertEquals(TrackingState.NotTracking, awaitItem())
                    session.emitTracking(TrackingState.Tracking)
                    assertEquals(TrackingState.Tracking, awaitItem())
                    session.pause()
                    assertEquals(TrackingState.NotTracking, awaitItem())
                }
                assertEquals(ArSessionState.Paused, awaitItem())
            }
        }

    @Test
    fun skeleton_coreAr_sessionStartFailure_reportedAsFailedState() {
        val session = FakeArSession(startError = ArSessionError.CAMERA_UNAVAILABLE)

        session.start()

        assertEquals(ArSessionState.Failed(ArSessionError.CAMERA_UNAVAILABLE), session.state.value)
    }

    @Test
    fun skeleton_coreAr_trackingState_onlyEstablishedTrackingEnablesActions() {
        assertTrue(TrackingState.Tracking.isTracking)
        assertFalse(TrackingState.Limited(TrackingLimitedReason.EXCESSIVE_MOTION).isTracking)
        assertFalse(TrackingState.NotTracking.isTracking)
    }

    @Test
    fun skeleton_coreAr_availability_onlySupportedDeviceStartsSession() =
        runTest {
            val checker = FakeArAvailabilityChecker(ArAvailability.UNKNOWN)

            assertFalse(checker.check().canStartSession)
            checker.result = ArAvailability.SUPPORTED
            assertTrue(checker.check().canStartSession)
            assertEquals(2, checker.checks)
            assertEquals(
                listOf(ArAvailability.SUPPORTED),
                ArAvailability.entries.filter { it.canStartSession },
            )
        }

    @Test
    fun skeleton_coreAr_roomModel_wallLengthInMetersOnFloorPlane() {
        val wall = Wall("w1", FloorPoint(0.0, 0.0), FloorPoint(3.0, 4.0), heightMeters = 2.5)

        assertEquals(5.0, wall.lengthMeters, 1e-9)
    }

    @Test
    fun skeleton_coreAr_roomModel_rejectsOpeningOnUnknownWall() {
        val wall = Wall("w1", FloorPoint(0.0, 0.0), FloorPoint(4.0, 0.0), heightMeters = 2.5)
        val door = Opening("d1", "w2", OpeningType.DOOR, offsetMeters = 1.0, widthMeters = 0.9, heightMeters = 2.0)

        assertThrows(IllegalArgumentException::class.java) { RoomModel(walls = listOf(wall), openings = listOf(door)) }
        assertEquals(1, RoomModel(listOf(wall), listOf(door.copy(wallId = "w1"))).openings.size)
    }

    @Test
    fun skeleton_coreAr_roomModel_rejectsInvalidGeometry() {
        val point = FloorPoint(1.0, 1.0)

        assertThrows(IllegalArgumentException::class.java) { Wall("w1", point, point, heightMeters = 2.5) }
        assertThrows(IllegalArgumentException::class.java) {
            Wall("w1", point, FloorPoint(2.0, 1.0), heightMeters = 0.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Opening("o1", "w1", OpeningType.WINDOW, offsetMeters = 1.0, widthMeters = 1.2, heightMeters = -1.0)
        }
    }
}
