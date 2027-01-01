package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.setup.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** What to draw over the camera image, in the points of the view (docs/design/screens/room-scan.md, 4.1). */
internal data class ScanDrawing(
    val walls: List<ScreenLine>,
    /** From the last corner to the reticle. */
    val nextWall: ScreenLine?,
    val openings: List<ScreenLine>,
    val firstCorner: ScreenPoint?,
    val otherCorners: List<ScreenPoint>,
    /** In the middle of the visible part of each wall. */
    val lengths: List<ScreenLength>,
    val reticle: ScreenReticle?,
) {
    /** The reticle is at the first corner. */
    val isClosing get() = (reticle as? ScreenReticle.OnSurface)?.rings.orEmpty().size > 1
}

internal data class ScreenLength(
    val at: ScreenPoint,
    val meters: Double,
)

internal sealed interface ScreenReticle {
    /** Nothing to aim at: a dashed ring in the centre of the screen. */
    data object Searching : ScreenReticle

    /** Rings that lie on the floor or on the wall. */
    data class OnSurface(
        val center: ScreenPoint,
        val rings: List<List<ScreenLine>>,
    ) : ScreenReticle
}

/** The scan as the phone sees it through [lens], or null when nothing is scanned now. */
internal fun RoomScanModel.drawing(lens: ScanLens): ScanDrawing? {
    val scanning = state.value as? RoomScanState.Scanning ?: return null
    val floor = floorHeight
    // Without tracking the pose of the phone is wrong, and so is every line.
    val isReliable = isTracking && floor != null
    return if (isReliable) {
        drawing(lens, scanning.step, checkNotNull(floor))
    } else {
        ScanDrawing(emptyList(), null, emptyList(), null, emptyList(), emptyList(), searching(scanning.step))
    }
}

private fun RoomScanModel.drawing(
    lens: ScanLens,
    step: ScanStep,
    floor: Double,
): ScanDrawing {
    val corners = plan.corners.map { it.point.toWorld(floor) }
    val closes = step == ScanStep.Corners(CornerReticle.CLOSES_OUTLINE)
    val target = if (closes) corners.first() else aim?.toWorld(floor)
    val next = corners.lastOrNull()?.takeIf { step is ScanStep.Corners }
    val walls = plan.walls.map { lens.line(it.start.toWorld(floor), it.end.toWorld(floor)) to it.length }
    val nextWall = if (next != null && target != null) lens.line(next, target) else null
    val nextLength = if (next != null && target != null) next.distanceTo(target) else 0.0
    return ScanDrawing(
        walls = walls.mapNotNull { it.first },
        nextWall = nextWall,
        openings = openingOutlines(floor).flatMap { lens.polygon(it) },
        firstCorner = corners.firstOrNull()?.let(lens::point),
        otherCorners = corners.drop(1).mapNotNull(lens::point),
        lengths =
            (walls + (nextWall to nextLength)).mapNotNull { (line, meters) ->
                line?.let { ScreenLength(it.middle, meters) }
            },
        reticle =
            when {
                target != null && step is ScanStep.Corners -> lens.floorReticle(target, isDouble = closes)
                else -> wallReticle(lens, floor)
            } ?: searching(step),
    )
}

private fun searching(step: ScanStep) =
    ScreenReticle.Searching.takeIf { step is ScanStep.Corners || step is ScanStep.MarkingOpening }

/** Saved openings, the one in the sheet and the one that the user marks. */
private fun RoomScanModel.openingOutlines(floor: Double): List<List<Vector3>> {
    val step = (state.value as? RoomScanState.Scanning)?.step
    val edited = (step as? ScanStep.EditingOpening)?.opening
    val saved = plan.openings.filter { it.id != edited?.id } + listOfNotNull(edited)
    val start = openingStart
    val end = wallAim
    val marked =
        if (step is ScanStep.MarkingOpening && start != null && end != null) {
            val isWindow = step.type == OpeningType.WINDOW
            val bottom = if (isWindow) minOf(start.aim.height, end.aim.height) else 0.0
            listOf(
                rectangle(
                    plan.walls[start.wallIndex],
                    start.aim.offset..end.aim.offset,
                    bottom..maxOf(start.aim.height, end.aim.height),
                    floor,
                ),
            )
        } else {
            emptyList()
        }
    return saved.map {
        rectangle(
            plan.walls[it.wallIndex],
            it.offsetMeters - it.widthMeters / 2..it.offsetMeters + it.widthMeters / 2,
            it.sillHeightMeters..it.sillHeightMeters + it.heightMeters,
            floor,
        )
    } + marked
}

private fun rectangle(
    wall: FloorSegment,
    along: ClosedFloatingPointRange<Double>,
    up: ClosedFloatingPointRange<Double>,
    floor: Double,
): List<Vector3> {
    val left = wall.at(along.start)
    val right = wall.at(along.endInclusive)
    return listOf(
        left.toWorld(floor + up.start),
        right.toWorld(floor + up.start),
        right.toWorld(floor + up.endInclusive),
        left.toWorld(floor + up.endInclusive),
    )
}

private fun RoomScanModel.wallReticle(
    lens: ScanLens,
    floor: Double,
): ScreenReticle? {
    val point = wallAim ?: return null
    val wall = plan.walls[point.wallIndex]
    val along = (wall.end.toWorld(floor) - wall.start.toWorld(floor)) * (1 / wall.length)
    return lens.reticle(wall.at(point.aim.offset).toWorld(floor + point.aim.height), along, UP, isDouble = false)
}

private fun ScanLens.floorReticle(
    center: Vector3,
    isDouble: Boolean,
) = reticle(center, Vector3(1.0, 0.0, 0.0), Vector3(0.0, 0.0, 1.0), isDouble)

/** [right] and [up] are unit vectors along the surface. */
private fun ScanLens.reticle(
    center: Vector3,
    right: Vector3,
    up: Vector3,
    isDouble: Boolean,
): ScreenReticle? {
    val screenCenter = point(center) ?: return null
    // As large on the screen from any distance.
    val radius = center.distanceTo(position) * RETICLE_RADIUS
    val radiuses = if (isDouble) listOf(radius, radius * OUTER_RING) else listOf(radius)
    return ScreenReticle.OnSurface(
        screenCenter,
        radiuses.map { size ->
            polygon(
                List(RING_POINTS) {
                    val angle = 2 * PI * it / RING_POINTS
                    center + right * (size * cos(angle)) + up * (size * sin(angle))
                },
            )
        },
    )
}

private fun ScanLens.polygon(points: List<Vector3>): List<ScreenLine> =
    points.indices.mapNotNull { line(points[it], points[(it + 1) % points.size]) }

private fun Vector3.distanceTo(other: Vector3) = (this - other).let { sqrt(it.dot(it)) }

private val UP = Vector3(0.0, 1.0, 0.0)
private const val RETICLE_RADIUS = 0.05
private const val OUTER_RING = 1.5
private const val RING_POINTS = 32
