package com.roomplannerar.core.ar.scan

import com.google.ar.core.Anchor
import com.google.ar.core.Camera
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.roomplannerar.core.ar.model.FloorPoint
import com.roomplannerar.core.ar.view.toCameraPose

/** The same lens as SceneView draws with. */
internal fun Camera.toScanLens(): ScanLens {
    val projection = FloatArray(MATRIX_SIZE)
    getProjectionMatrix(projection, 0, NEAR, FAR)
    return scanLens(displayOrientedPose, projection)
}

internal fun scanLens(
    pose: Pose,
    projection: FloatArray,
) = ScanLens(
    camera = pose.toCameraPose(),
    scaleX = projection[0].toDouble(),
    scaleY = projection[5].toDouble(),
    shiftX = projection[8].toDouble(),
    shiftY = projection[9].toDouble(),
)

/** The horizontal surfaces that ARCore sees now. */
internal fun Session.upwardSurfaces(): List<UpwardSurface> =
    getAllTrackables(Plane::class.java)
        .filter {
            it.type == Plane.Type.HORIZONTAL_UPWARD_FACING &&
                it.trackingState == TrackingState.TRACKING &&
                it.subsumedBy == null
        }.map { UpwardSurface(it.centerPose.ty().toDouble(), it.extentX.toDouble() * it.extentZ) }

/**
 * Keeps the corners where they are in the room: ARCore corrects its map of the world all the time, most of all when the
 * user comes back to the first corner, and its anchors follow. For one ARCore session.
 */
internal class CornerAnchors {
    private val anchors = mutableMapOf<ScanCorner, Anchor>()

    /** Only on a frame with normal tracking. */
    fun update(
        session: Session,
        model: RoomScanModel,
    ) {
        val corners = model.plan.corners
        (anchors.keys - corners.toSet()).forEach { anchors.remove(it)?.detach() }
        val floor = model.floorHeight ?: return
        corners.forEach { corner ->
            val anchor =
                anchors.getOrPut(corner) {
                    val point = corner.point
                    session.createAnchor(Pose.makeTranslation(point.x.toFloat(), floor.toFloat(), point.z.toFloat()))
                }
            if (anchor.trackingState == TrackingState.TRACKING) {
                val point = FloorPoint(anchor.pose.tx().toDouble(), anchor.pose.tz().toDouble())
                // The screen does not have to follow less than it shows.
                if (point.distanceTo(corner.point) > MIN_CORRECTION) model.plan.move(corner, point)
            }
        }
    }

    /** While the session is still open: every anchor costs ARCore work on each frame. */
    fun detach() {
        anchors.values.forEach { it.detach() }
        anchors.clear()
    }
}

private const val MATRIX_SIZE = 16
private const val NEAR = 0.1f
private const val FAR = 100f
private const val MIN_CORRECTION = 0.001
