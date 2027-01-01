package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.model.FloorPoint
import com.roomplannerar.core.ar.setup.CameraPose

/** A point on the wall with the index [wallIndex]. */
internal data class WallPoint(
    val wallIndex: Int,
    val aim: WallAim,
)

/** Where the user aims: the mean of the last points on the floor that are near the newest one. */
internal class SteadyAim {
    private val points = ArrayDeque<Pair<Long, FloorPoint>>()

    fun add(
        timeMillis: Long,
        point: FloorPoint,
    ): FloorPoint {
        points.addLast(timeMillis to point)
        points.removeAll { (time, _) -> timeMillis - time > RoomScanSpec.AIM_MILLIS }
        val near = points.map { it.second }.filter { it.distanceTo(point) <= RoomScanSpec.AIM_STEADY_RADIUS }
        return FloorPoint(near.sumOf { it.x } / near.size, near.sumOf { it.z } / near.size)
    }

    fun clear() = points.clear()
}

/** The nearest of [walls] at the centre of the screen. */
internal fun CameraPose.aimAtWalls(
    walls: List<FloorSegment>,
    floor: Double,
): WallPoint? =
    walls
        .mapIndexedNotNull { index, wall ->
            aimAtWall(wall, floor)
                ?.takeIf { it.offset in 0.0..wall.length && it.height in RoomScanSpec.AIM_HEIGHTS }
                ?.let { WallPoint(index, it.on(wall)) }
        }.minByOrNull { it.aim.distance }

/** The wall with the index [wallIndex], also when the user aims past its edge. */
internal fun CameraPose.aimAtWall(
    walls: List<FloorSegment>,
    wallIndex: Int,
    floor: Double,
): WallPoint? = aimAtWall(walls[wallIndex], floor)?.let { WallPoint(wallIndex, it.on(walls[wallIndex])) }

private fun WallAim.on(wall: FloorSegment) =
    copy(
        offset = offset.coerceIn(0.0, wall.length),
        height = height.coerceIn(0.0, RoomScanSpec.AIM_HEIGHTS.endInclusive),
    )
