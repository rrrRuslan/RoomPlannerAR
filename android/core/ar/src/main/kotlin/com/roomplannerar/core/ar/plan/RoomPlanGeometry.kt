package com.roomplannerar.core.ar.plan

import com.roomplannerar.core.ar.model.FloorPoint
import com.roomplannerar.core.ar.model.Opening
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.model.RoomModel
import com.roomplannerar.core.ar.model.RoomObject
import com.roomplannerar.core.ar.model.ScanMode
import com.roomplannerar.core.ar.model.Wall
import com.roomplannerar.core.ar.scan.FloorSegment
import kotlin.math.cos
import kotlin.math.sin

/** A wall with [inward], the direction across it into the room, 1 m long. */
internal class PlanWall(
    val line: FloorSegment,
    val inward: FloorPoint,
)

/** What to draw of a room from above, in meters on the floor. */
internal class RoomPlanGeometry(
    model: RoomModel,
) {
    /** The whole walls, for their lengths. */
    val walls: List<PlanWall>

    /** The parts of the walls between the doors, windows and passages. */
    val solidWalls: List<FloorSegment>

    /** The openings as parts of their walls. */
    val doors: List<PlanWall>
    val windows: List<FloorSegment>

    /** The corners of each object in order. */
    val objects: List<List<FloorPoint>> = model.objects.map { it.footprint() }

    /** Everything that has to fit on the screen. */
    val points: List<FloorPoint>

    init {
        val openings = model.openings.groupBy { it.wallId }
        walls = model.walls.map { PlanWall(it.line, model.inward(it.line)) }
        val spans =
            model.walls.zip(walls) { wall, plan ->
                plan to openings[wall.id].orEmpty().mapNotNull { opening -> opening.span(wall)?.let { opening to it } }
            }
        solidWalls = spans.flatMap { (wall, parts) -> wall.line.without(parts.map { it.second }) }
        doors =
            spans.flatMap { (wall, parts) ->
                parts
                    .filter { it.first.type == OpeningType.DOOR }
                    .map { PlanWall(wall.line.part(it.second), wall.inward) }
            }
        windows =
            spans.flatMap { (wall, parts) ->
                parts.filter { it.first.type == OpeningType.WINDOW }.map { wall.line.part(it.second) }
            }
        points = walls.flatMap { listOf(it.line.start, it.line.end) } + objects.flatten()
    }
}

private val Wall.line get() = FloorSegment(start, end)

private fun FloorSegment.part(span: ClosedRange<Double>) = FloorSegment(at(span.start), at(span.endInclusive))

/** Where the opening is along its wall; an automatic scan may put it partly or wholly past the end. */
private fun Opening.span(wall: Wall): ClosedRange<Double>? {
    val start = (offsetMeters - widthMeters / 2).coerceAtLeast(0.0)
    val end = (offsetMeters + widthMeters / 2).coerceAtMost(wall.lengthMeters)
    return if (start < end) start..end else null
}

private fun FloorSegment.without(spans: List<ClosedRange<Double>>): List<FloorSegment> {
    val parts = mutableListOf<FloorSegment>()
    var from = 0.0
    spans.sortedBy { it.start }.forEach { span ->
        if (span.start > from) parts += part(from..span.start)
        from = maxOf(from, span.endInclusive)
    }
    if (from < length) parts += part(from..length)
    return parts
}

private fun RoomModel.inward(line: FloorSegment): FloorPoint {
    val across = FloorPoint(-(line.end.z - line.start.z) / line.length, (line.end.x - line.start.x) / line.length)
    val isInward =
        if (scanMode == ScanMode.GUIDED) {
            // The walls go round the room in order: the sign of the area tells which way.
            walls.sumOf { it.start.x * it.end.z - it.end.x * it.start.z } > 0
        } else {
            // In any order: the room is where the middle of all walls is.
            val middleX = walls.sumOf { it.start.x + it.end.x } / (2 * walls.size)
            val middleZ = walls.sumOf { it.start.z + it.end.z } / (2 * walls.size)
            (middleX - line.start.x) * across.x + (middleZ - line.start.z) * across.z >= 0
        }
    return if (isInward) across else FloorPoint(-across.x, -across.z)
}

private fun RoomObject.footprint(): List<FloorPoint> {
    val width = widthMeters / 2
    val depth = depthMeters / 2
    return listOf(-width to -depth, width to -depth, width to depth, -width to depth).map { (x, z) ->
        FloorPoint(
            position.x + x * cos(rotationRadians) + z * sin(rotationRadians),
            position.z - x * sin(rotationRadians) + z * cos(rotationRadians),
        )
    }
}
