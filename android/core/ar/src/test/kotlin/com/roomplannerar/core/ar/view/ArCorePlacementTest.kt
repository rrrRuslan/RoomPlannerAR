package com.roomplannerar.core.ar.view

import com.google.ar.core.Anchor
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.roomplannerar.core.ar.placement.ArModel
import com.roomplannerar.core.ar.placement.ArPlacementMode
import com.roomplannerar.core.ar.placement.ArPlacementModel
import com.roomplannerar.core.ar.placement.ItemBox
import com.roomplannerar.core.ar.placement.ItemPose
import com.roomplannerar.core.ar.placement.PlacementSurface
import com.roomplannerar.core.ar.placement.Ray
import com.roomplannerar.core.ar.placement.Reticle
import com.roomplannerar.core.ar.placement.SceneItem
import com.roomplannerar.core.ar.placement.ViewPoint
import com.roomplannerar.core.ar.placement.assertClose
import com.roomplannerar.core.ar.setup.Vector3
import dev.romainguy.kotlin.math.Float3
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.sqrt

/** What core:ar takes from ARCore and gives it; ARCore itself needs a phone. */
class ArCorePlacementTest {
    /** 4 x 2 m, 2 m in front of the phone, with one corner cut. */
    private val floor = plane(Plane.Type.HORIZONTAL_UPWARD_FACING, Pose.makeTranslation(0f, 0f, -2f))
    private val session =
        mockk<Session> {
            every { getAllTrackables(Plane::class.java) } answers { listOf(floor) }
        }
    private val cameraPose = Pose(floatArrayOf(0f, 1.5f, 0f), rotationX(-0.6435011f))
    private val projection = FloatArray(16).also { it[0] = 3.2f }.also { it[5] = 1.6f }

    @Test
    fun arPlacement_placementReticle_planeOfArCore() {
        val surface = floor.toSurface()

        assertEquals(PlacementSurface.FLOOR, surface.type)
        assertClose(Vector3(0.0, 1.0, 0.0), surface.normal)
        assertEquals(4.0, surface.width, 1e-6)
        assertEquals(2.0, surface.length, 1e-6)
        assertEquals(floor, surface.source)
        val down = Vector3(0.0, -1.0, 0.0)
        assertEquals(1.0, surface.distance(Ray(Vector3(-1.9, 1.0, -2.9), down))!!, 1e-6)
        // The cut corner.
        assertNull(surface.distance(Ray(Vector3(1.9, 1.0, -1.1), down)))
        assertNull(surface.distance(Ray(Vector3(-2.1, 1.0, -2.0), down)))
    }

    @Test
    fun arPlacement_placementSurfaceByModelType_planeTypesOfArCore() {
        val pose = Pose.IDENTITY
        assertEquals(PlacementSurface.WALL, plane(Plane.Type.VERTICAL, pose).toSurface().type)
        assertEquals(PlacementSurface.CEILING, plane(Plane.Type.HORIZONTAL_DOWNWARD_FACING, pose).toSurface().type)
    }

    @Test
    fun arPlacement_placementReticle_joinedAndLostPlanesDoNotCount() {
        every { session.getAllTrackables(Plane::class.java) } returns
            listOf(
                floor,
                plane(Plane.Type.VERTICAL, Pose.IDENTITY).also { every { it.subsumedBy } returns floor },
                plane(Plane.Type.VERTICAL, Pose.IDENTITY).also {
                    every { it.trackingState } returns TrackingState.PAUSED
                },
            )

        assertEquals(listOf(floor), session.surfaces().map { it.source })
    }

    @Test
    fun arPlacement_confirmPlacement_itemIsAnchoredAndFollowsTheAnchor() {
        val placement = ArPlacementModel()
        val anchors = ItemAnchors()
        val anchor = anchor(Pose.IDENTITY)
        every { floor.createAnchor(any()) } returns anchor
        val item = placement.place()

        anchors.update(session, placement)
        verify(exactly = 1) { floor.createAnchor(match { it.tz() == -2f }) }

        // ARCore finds that the floor is 2 cm lower and turns the world a little; the tilt is not for the item.
        every { anchor.pose } returns Pose(floatArrayOf(0f, -0.02f, -2f), rotationY(0.1f)).compose(TILT)
        anchors.update(session, placement)
        assertClose(Vector3(0.0, -0.02, -2.0), item.pose.position)
        assertEquals(Math.toDegrees(0.1), item.pose.yawDegrees, 0.05)

        // The tracking of the anchor is lost for a while.
        every { anchor.trackingState } returns TrackingState.PAUSED
        every { anchor.pose } returns Pose.IDENTITY
        anchors.update(session, placement)
        assertClose(Vector3(0.0, -0.02, -2.0), item.pose.position)
        verify(exactly = 1) { floor.createAnchor(any()) }
    }

    @Test
    fun arPlacement_moveAPlacedModel_itemIsAnchoredAgainAfterTheGesture() {
        val placement = ArPlacementModel()
        val anchors = ItemAnchors()
        val first = anchor(Pose.makeTranslation(0f, 0f, -2f))
        every { floor.createAnchor(any()) } returns first
        val item = placement.place()
        anchors.update(session, placement)

        val finger = ViewPoint(0.0, 0.0)
        placement.onMoveStart(finger, finger)
        placement.onMove(ViewPoint(0.5, 0.0))
        val moved = item.pose
        anchors.update(session, placement)
        // The anchor does not pull the item back from under the finger.
        assertEquals(moved, item.pose)
        verify(exactly = 1) { floor.createAnchor(any()) }

        placement.onMoveEnd()
        val second = anchor(moved.toPose())
        every { floor.createAnchor(any()) } returns second
        anchors.update(session, placement)
        verify { first.detach() }
        verify(exactly = 2) { floor.createAnchor(any()) }

        placement.onLongPress(ViewPoint(0.5, 0.0))
        placement.delete()
        anchors.update(session, placement)
        verify { second.detach() }
    }

    @Test
    fun arPlacement_confirmPlacement_lostPlaneIsReplacedByTheWorld() {
        val placement = ArPlacementModel()
        val anchor = anchor(Pose.IDENTITY)
        every { session.createAnchor(any()) } returns anchor
        placement.place()
        every { floor.trackingState } returns TrackingState.STOPPED

        ItemAnchors().update(session, placement)

        verify { session.createAnchor(any()) }
    }

    @Test
    fun arPlacement_placementSurfaceByModelType_poseWithoutTilt() {
        val pose = ItemPose(Vector3(1.0, 0.5, -2.0), 135.0)
        val back = pose.toPose().toItemPose()

        assertClose(pose.position, back.position)
        assertEquals(135.0, back.yawDegrees, 1e-4)
    }

    @Test
    fun arPlacement_placementReticle_reticleLiesOnTheSurface() {
        val position = Vector3(1.0, 1.5, -4.0)
        listOf(Vector3(0.0, 1.0, 0.0), Vector3(0.0, 0.0, 1.0), Vector3(-1.0, 0.0, 0.0), Vector3(0.0, -1.0, 0.0))
            .forEach { normal ->
                val transform = Reticle(position, normal, fits = true).toTransform()
                assertEquals(Float3(1f, 1.5f, -4f), transform.position)
                val axes = listOf(transform.x.xyz, transform.y.xyz, transform.z.xyz)
                assertClose(normal, axes[2].let { Vector3(it.x.toDouble(), it.y.toDouble(), it.z.toDouble()) })
                axes.forEach { assertEquals(1f, sqrt(it.x * it.x + it.y * it.y + it.z * it.z), 1e-6f) }
            }
    }

    /** A chair, 2 m in front of the phone. */
    private fun ArPlacementModel.place(): SceneItem {
        onSession(isReady = true, isTracking = true)
        add(ArModel("chair", File("chair.glb"), PlacementSurface.FLOOR))
        onLoaded(loading.value!!, ItemBox(Vector3(0.0, 0.4, 0.0), Vector3(0.3, 0.4, 0.3)))
        listOf(0L, 800L).forEach { onFrame(it, cameraView(cameraPose, projection), session::surfaces) }
        check(confirm() && state.value.mode == ArPlacementMode.Idle)
        return items.single()
    }

    private fun anchor(pose: Pose) =
        mockk<Anchor>(relaxUnitFun = true) {
            every { trackingState } returns TrackingState.TRACKING
            every { this@mockk.pose } returns pose
        }

    private fun plane(
        planeType: Plane.Type,
        pose: Pose,
    ) = mockk<Plane> {
        every { type } returns planeType
        every { trackingState } returns TrackingState.TRACKING
        every { subsumedBy } returns null
        every { centerPose } returns pose
        every { extentX } returns 4f
        every { extentZ } returns 2f
        every { polygon } answers {
            FloatBuffer.wrap(floatArrayOf(-2f, -1f, 2f, -1f, 2f, 0.5f, 1.5f, 1f, -2f, 1f))
        }
    }

    private companion object {
        val TILT = Pose(floatArrayOf(0f, 0f, 0f), rotationX(0.02f))

        fun rotationX(angle: Float) = floatArrayOf(kotlin.math.sin(angle / 2), 0f, 0f, kotlin.math.cos(angle / 2))

        fun rotationY(angle: Float) = floatArrayOf(0f, kotlin.math.sin(angle / 2), 0f, kotlin.math.cos(angle / 2))
    }
}
