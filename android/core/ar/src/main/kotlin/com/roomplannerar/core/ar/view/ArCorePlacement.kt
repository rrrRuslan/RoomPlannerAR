package com.roomplannerar.core.ar.view

import com.google.ar.core.Anchor
import com.google.ar.core.Camera
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.roomplannerar.core.ar.placement.ArPlacementModel
import com.roomplannerar.core.ar.placement.CameraView
import com.roomplannerar.core.ar.placement.ItemPose
import com.roomplannerar.core.ar.placement.PlacementSurface
import com.roomplannerar.core.ar.placement.SceneItem
import com.roomplannerar.core.ar.placement.SurfacePlane
import com.roomplannerar.core.ar.placement.toYawDegrees
import com.roomplannerar.core.ar.setup.Vector3
import kotlin.math.cos
import kotlin.math.sin

/** The same lens as SceneView draws with. */
internal fun Camera.toCameraView(): CameraView {
    val projection = FloatArray(MATRIX_SIZE)
    getProjectionMatrix(projection, 0, NEAR, FAR)
    return cameraView(displayOrientedPose, projection)
}

internal fun cameraView(
    pose: Pose,
    projection: FloatArray,
) = CameraView(
    pose = pose.toCameraPose(),
    scaleX = projection[0].toDouble(),
    scaleY = projection[5].toDouble(),
    shiftX = projection[8].toDouble(),
    shiftY = projection[9].toDouble(),
)

/** The surfaces that ARCore sees now. */
internal fun Session.surfaces(): List<SurfacePlane> =
    getAllTrackables(Plane::class.java)
        .filter { it.trackingState == TrackingState.TRACKING && it.subsumedBy == null }
        .map(Plane::toSurface)

internal fun Plane.toSurface(): SurfacePlane {
    val points = polygon
    return SurfacePlane(
        type =
            when (type) {
                Plane.Type.HORIZONTAL_UPWARD_FACING -> PlacementSurface.FLOOR
                Plane.Type.HORIZONTAL_DOWNWARD_FACING -> PlacementSurface.CEILING
                Plane.Type.VERTICAL -> PlacementSurface.WALL
            },
        center = centerPose.position(),
        xAxis = centerPose.xAxis.toVector(),
        zAxis = centerPose.zAxis.toVector(),
        width = extentX.toDouble(),
        length = extentZ.toDouble(),
        // Pairs of x and z.
        outline = (0 until points.limit() / 2).map { points[2 * it].toDouble() to points[2 * it + 1].toDouble() },
        source = this,
    )
}

/**
 * Keeps the placed items where they are in the room: ARCore corrects its map of the world all the time, and its anchors
 * follow. For one ARCore session.
 */
internal class ItemAnchors {
    private class ItemAnchor(
        val anchor: Anchor,
        val placeVersion: Int,
    )

    private val anchors = mutableMapOf<Int, ItemAnchor>()

    /** Only on a frame with normal tracking. */
    fun update(
        session: Session,
        placement: ArPlacementModel,
    ) {
        (anchors.keys - placement.items.map { it.id }.toSet()).forEach { anchors.remove(it)?.anchor?.detach() }
        placement.items.filter { it !== placement.held }.forEach { item ->
            val current = anchors[item.id]
            val isStopped = current?.anchor?.trackingState == TrackingState.STOPPED
            if (current == null || isStopped || current.placeVersion != item.placeVersion) {
                current?.anchor?.detach()
                anchors[item.id] = ItemAnchor(session.anchor(item), item.placeVersion)
            } else if (current.anchor.trackingState == TrackingState.TRACKING) {
                item.pose = current.anchor.pose.toItemPose()
            }
        }
    }

    /** An anchor of the plane follows it when ARCore finds that the floor is a little lower. */
    private fun Session.anchor(item: SceneItem): Anchor {
        val plane = generateSequence(item.surface as? Plane) { it.subsumedBy }.lastOrNull()
        val pose = item.pose.toPose()
        return if (plane?.trackingState == TrackingState.TRACKING) plane.createAnchor(pose) else createAnchor(pose)
    }
}

internal fun ItemPose.toPose(): Pose {
    val half = Math.toRadians(yawDegrees) / 2
    return Pose(
        floatArrayOf(position.x.toFloat(), position.y.toFloat(), position.z.toFloat()),
        floatArrayOf(0f, sin(half).toFloat(), 0f, cos(half).toFloat()),
    )
}

/** Without the small tilt that a correction may give: a model stands upright. */
internal fun Pose.toItemPose() = ItemPose(position(), zAxis.toVector().toYawDegrees())

private fun Pose.position() = Vector3(tx().toDouble(), ty().toDouble(), tz().toDouble())

private const val MATRIX_SIZE = 16
private const val NEAR = 0.1f
private const val FAR = 100f
