package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.model.FloorPoint
import com.roomplannerar.core.ar.model.Opening
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.model.RoomModel
import com.roomplannerar.core.ar.model.ScanMode
import com.roomplannerar.core.ar.model.Wall

/** [point] follows the corrections of the AR engine until the outline is closed. */
internal class ScanCorner(
    var point: FloorPoint,
)

/** What the user has marked so far: corners, openings and the height. Knows nothing about the camera. */
@Suppress("TooManyFunctions") // Corners, height and openings depend on each other.
internal class ScanPlan(
    private val units: LengthUnits,
    private val newId: () -> String,
) {
    private val _corners = mutableListOf<ScanCorner>()
    val corners: List<ScanCorner> get() = _corners

    var isClosed = false
        private set

    var openings: List<ScanOpening> = emptyList()
        private set

    private var heightMeters: Double? = units.defaultHeight

    val height: WallHeight
        get() {
            val meters = heightMeters
            val problem =
                when {
                    meters == null || !units.isWallHeight(meters) -> HeightProblem.OUT_OF_RANGE
                    openings.any { it.top > meters + RoomScanSpec.EPSILON } -> HeightProblem.LOWER_THAN_OPENING
                    else -> null
                }
            return WallHeight(meters, problem)
        }

    /** In the order of the corners. */
    val walls: List<FloorSegment>
        get() {
            val points = corners.map { it.point }
            val open = points.zipWithNext(::FloorSegment)
            return if (isClosed) open + FloorSegment(points.last(), points.first()) else open
        }

    // Corners.

    /** Whether a corner at [point] would close the outline. */
    fun closesAt(point: FloorPoint) = corners.size >= RoomScanSpec.MIN_CORNERS && isAtFirst(point)

    /** Adds a corner or closes the outline; only while it is open. */
    fun mark(point: FloorPoint): MarkProblem? {
        val closes = closesAt(point)
        val end = if (closes) corners.first().point else point
        val wall = corners.lastOrNull()?.let { FloorSegment(it.point, end) }
        val problem =
            when {
                wall == null -> null
                corners.size == RoomScanSpec.MIN_CORNERS - 1 && isAtFirst(point) -> MarkProblem.TOO_FEW_CORNERS
                else -> outlineProblem(walls + wall, closes)
            }
        when {
            problem != null -> {}

            closes -> {
                isClosed = true
            }

            else -> {
                _corners += ScanCorner(point)
            }
        }
        return problem
    }

    /** Returns the number of the openings that are gone with the wall. */
    fun undo(): Int {
        if (isClosed) isClosed = false else _corners.removeLastOrNull()
        val before = openings.size
        openings = openings.filter { it.wallIndex < walls.size }
        return before - openings.size
    }

    /** A correction of the AR engine. The openings keep their places on the walls, so with them nothing moves. */
    fun move(
        corner: ScanCorner,
        point: FloorPoint,
    ) {
        if (!isClosed && openings.isEmpty()) corner.point = point
    }

    private fun isAtFirst(point: FloorPoint) =
        corners.first().point.distanceTo(point) <= RoomScanSpec.SNAP_TO_FIRST_CORNER

    /**
     * Of the last wall, or of every wall when the outline [closes]: until then the corrections of the AR engine may
     * have made an older wall too short or moved it over another one.
     */
    private fun outlineProblem(
        walls: List<FloorSegment>,
        closes: Boolean,
    ): MarkProblem? {
        val checked = if (closes) walls.indices else walls.lastIndex..walls.lastIndex
        return when {
            checked.any { walls[it].length < RoomScanSpec.MIN_WALL_LENGTH - RoomScanSpec.EPSILON } -> {
                MarkProblem.WALL_TOO_SHORT
            }

            checked.any { last -> (0 until last).any { walls.cross(it, last, closes) } } -> {
                MarkProblem.WALLS_CROSS
            }

            else -> {
                null
            }
        }
    }

    private fun List<FloorSegment>.cross(
        first: Int,
        second: Int,
        closes: Boolean,
    ): Boolean =
        when {
            second == first + 1 -> this[first].goesBackAlong(this[second])
            closes && first == 0 && second == lastIndex -> this[second].goesBackAlong(this[first])
            else -> this[first].meets(this[second])
        }

    /** Neighbours share a corner, so they only cross when one goes back along the other. */
    private fun FloorSegment.goesBackAlong(next: FloorSegment) = next.touches(start) || touches(next.end)

    // Height.

    fun setHeight(meters: Double?) {
        heightMeters = meters?.takeIf { it.isFinite() }?.let(units::round)
    }

    // Openings.

    /** A new opening between two points of the wall, not saved yet; null when it is too small. */
    fun measure(
        type: OpeningType,
        wallIndex: Int,
        first: WallAim,
        second: WallAim,
    ): ScanOpening? {
        val left = minOf(first.offset, second.offset)
        val right = maxOf(first.offset, second.offset)
        val bottom = if (type == OpeningType.WINDOW) minOf(first.height, second.height) else 0.0
        val top = maxOf(first.height, second.height)
        if (minOf(right - left, top - bottom) < RoomScanSpec.MIN_OPENING_SIZE) return null
        val length = walls[wallIndex].length
        val width = units.round(right - left, max = length)
        return ScanOpening(
            id = newId(),
            wallIndex = wallIndex,
            type = type,
            offsetMeters = fit((left + right) / 2, width, length),
            widthMeters = width,
            heightMeters = units.round(top - bottom),
            sillHeightMeters = units.round(bottom),
        )
    }

    /** Adds [opening] or replaces the one with its id. Near the end of the wall it moves to fit. */
    fun save(opening: ScanOpening): OpeningProblem? {
        val sizes = listOf(opening.widthMeters, opening.heightMeters, opening.sillHeightMeters)
        if (sizes.any { !it.isFinite() || it < 0 }) return OpeningProblem.WRONG_SIZE
        val length = walls[opening.wallIndex].length
        val width = units.round(opening.widthMeters)
        val isWindow = opening.type == OpeningType.WINDOW
        val saved =
            opening.copy(
                offsetMeters = fit(opening.offsetMeters, width, length),
                widthMeters = width,
                heightMeters = units.round(opening.heightMeters),
                sillHeightMeters = if (isWindow) units.round(opening.sillHeightMeters) else 0.0,
            )
        val problem = problem(saved, length)
        if (problem == null) {
            val isNew = openings.none { it.id == saved.id }
            openings = if (isNew) openings + saved else openings.map { if (it.id == saved.id) saved else it }
        }
        return problem
    }

    fun delete(id: String) {
        openings = openings.filter { it.id != id }
    }

    private fun problem(
        opening: ScanOpening,
        wallLength: Double,
    ): OpeningProblem? {
        // A wrong height has its own message, and then it says nothing about the openings.
        val wallHeight = heightMeters?.takeIf(units::isWallHeight)
        return when {
            opening.widthMeters <= 0 || opening.heightMeters <= 0 -> OpeningProblem.WRONG_SIZE
            opening.widthMeters > wallLength + RoomScanSpec.EPSILON -> OpeningProblem.DOES_NOT_FIT_WALL
            wallHeight != null && opening.top > wallHeight + RoomScanSpec.EPSILON -> OpeningProblem.TALLER_THAN_WALLS
            openings.any { it.id != opening.id && it.overlaps(opening) } -> OpeningProblem.OVERLAPS
            else -> null
        }
    }

    private fun fit(
        offset: Double,
        width: Double,
        wallLength: Double,
    ): Double = if (width >= wallLength) wallLength / 2 else offset.coerceIn(width / 2, wallLength - width / 2)

    // Result.

    /**
     * The axes are those of the AR session, X and Z on the floor, and the first corner is 0, 0.
     *
     * @throws IllegalArgumentException the scan is not a valid room model
     */
    fun toRoomModel(): RoomModel {
        val origin = corners.first().point
        val points = corners.map { FloorPoint(it.point.x - origin.x, it.point.z - origin.z) }
        val height = requireNotNull(heightMeters)
        val walls =
            points.mapIndexed { index, point -> Wall(newId(), point, points[(index + 1) % points.size], height) }
        return RoomModel(
            scanMode = ScanMode.GUIDED,
            walls = walls,
            openings =
                openings.map {
                    Opening(
                        id = it.id,
                        wallId = walls[it.wallIndex].id,
                        type = it.type,
                        offsetMeters = it.offsetMeters,
                        widthMeters = it.widthMeters,
                        heightMeters = it.heightMeters,
                        sillHeightMeters = it.sillHeightMeters,
                    )
                },
        )
    }
}

private val ScanOpening.top get() = sillHeightMeters + heightMeters

/** On the wall as a rectangle: a window may be over a door. */
private fun ScanOpening.overlaps(other: ScanOpening): Boolean {
    if (wallIndex != other.wallIndex) return false
    val right = minOf(offsetMeters + widthMeters / 2, other.offsetMeters + other.widthMeters / 2)
    val left = maxOf(offsetMeters - widthMeters / 2, other.offsetMeters - other.widthMeters / 2)
    val common = minOf(top, other.top) - maxOf(sillHeightMeters, other.sillHeightMeters)
    return right - left > RoomScanSpec.EPSILON && common > RoomScanSpec.EPSILON
}
