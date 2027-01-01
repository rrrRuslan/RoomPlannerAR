package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.model.FloorPoint
import com.roomplannerar.core.ar.setup.CameraPose
import com.roomplannerar.core.ar.setup.Vector3

/** The bottom of a wall. */
internal data class FloorSegment(
    val start: FloorPoint,
    val end: FloorPoint,
) {
    val length get() = start.distanceTo(end)

    fun at(offset: Double): FloorPoint {
        val share = offset / length
        return FloorPoint(start.x + (end.x - start.x) * share, start.z + (end.z - start.z) * share)
    }

    fun distanceTo(point: FloorPoint): Double {
        val dx = end.x - start.x
        val dz = end.z - start.z
        val lengthSquared = dx * dx + dz * dz
        if (lengthSquared == 0.0) return start.distanceTo(point)
        val share = ((point.x - start.x) * dx + (point.z - start.z) * dz) / lengthSquared
        return at(share.coerceIn(0.0, 1.0) * length).distanceTo(point)
    }

    fun touches(point: FloorPoint) = distanceTo(point) < RoomScanSpec.WALLS_TOUCH

    fun meets(other: FloorSegment): Boolean =
        crosses(other) || touches(other.start) || touches(other.end) || other.touches(start) || other.touches(end)

    private fun crosses(other: FloorSegment) =
        side(other.start) * side(other.end) < 0 && other.side(start) * other.side(end) < 0

    /** Positive on one side of the line, negative on the other. */
    private fun side(point: FloorPoint) =
        (end.x - start.x) * (point.z - start.z) - (end.z - start.z) * (point.x - start.x)
}

/** [distance] from the phone. */
internal data class FloorAim(
    val point: FloorPoint,
    val distance: Double,
)

/** Where the centre of the screen meets the endless floor at the height [floor], or null when it does not. */
internal fun CameraPose.aimAtFloor(floor: Double): FloorAim? {
    if (forward.y >= 0 || position.y <= floor) return null
    val distance = (floor - position.y) / forward.y
    val hit = position + forward * distance
    return FloorAim(FloorPoint(hit.x, hit.z), distance)
}

/** A point on the plane of a wall: [offset] from its start, [height] over the floor, [distance] from the phone. */
internal data class WallAim(
    val offset: Double,
    val height: Double,
    val distance: Double,
)

/** Where the centre of the screen meets the endless plane of [wall], or null when it looks along it or away. */
internal fun CameraPose.aimAtWall(
    wall: FloorSegment,
    floor: Double,
): WallAim? {
    val wallX = (wall.end.x - wall.start.x) / wall.length
    val wallZ = (wall.end.z - wall.start.z) / wall.length
    val towards = forward.x * wallZ - forward.z * wallX
    val distance = ((wall.start.x - position.x) * wallZ - (wall.start.z - position.z) * wallX) / towards
    if (towards in -ALONG_WALL..ALONG_WALL || distance <= 0) return null
    val hit = position + forward * distance
    val offset = (hit.x - wall.start.x) * wallX + (hit.z - wall.start.z) * wallZ
    return WallAim(offset, hit.y - floor, distance)
}

internal fun FloorPoint.toWorld(height: Double) = Vector3(x, height, z)

private const val ALONG_WALL = 1e-3
