package com.roomplannerar.core.ar.model

import kotlin.math.hypot

/**
 * The plan of one scanned room, `contracts/room-model.schema.json` version 1; [RoomModelJson] reads and writes it.
 *
 * Meters and radians. X and Z lie on the floor (Y = 0), Y is up, right-handed. On the screen draw X to the right and Z
 * down, otherwise the plan is mirrored. The constructors check the schema and `contracts/room-model/README.md` and
 * throw [IllegalArgumentException], so every instance can be saved.
 */
data class RoomModel(
    val scanMode: ScanMode,
    /** For [ScanMode.GUIDED] in the order of the corners: each wall starts where the previous one ends. */
    val walls: List<Wall>,
    val openings: List<Opening> = emptyList(),
    /** Always empty for [ScanMode.GUIDED]. */
    val objects: List<RoomObject> = emptyList(),
    /** The corners of the floor polygon from an automatic scan, or null when the scan gave none. */
    val floorOutline: List<FloorPoint>? = null,
) {
    init {
        require(walls.size in 1..MAX_ITEMS) { "The number of walls is ${walls.size}" }
        require(openings.size <= MAX_ITEMS && objects.size <= MAX_ITEMS) { "Too many openings or objects" }
        if (floorOutline != null) {
            require(floorOutline.size in MIN_CORNERS..MAX_ITEMS) { "The floor outline has ${floorOutline.size} points" }
            floorOutline.forEach(::requireCoordinates)
        }
        val ids = walls.map { it.id } + openings.map { it.id } + objects.map { it.id }
        require(ids.toSet().size == ids.size) { "Ids must be unique" }
        val wallIds = walls.map { it.id }.toSet()
        require(openings.all { it.wallId in wallIds }) { "An opening refers to an unknown wall" }
        if (scanMode == ScanMode.GUIDED) requireGuided()
    }

    private fun requireGuided() {
        require(walls.size >= MIN_CORNERS) { "A guided scan needs $MIN_CORNERS walls" }
        require(objects.isEmpty() && floorOutline == null) { "A guided scan has no objects and no floor outline" }
        val isClosed = walls.indices.all { walls[it].end == walls[(it + 1) % walls.size].start }
        require(isClosed) { "The walls of a guided scan must be a closed outline" }
    }

    companion object {
        /** Of walls, openings, objects and points of the floor outline. */
        const val MAX_ITEMS = 200
        private const val MIN_CORNERS = 3
    }
}

enum class ScanMode { AUTOMATIC, GUIDED }

/** A point on the floor plane. */
data class FloorPoint(
    val x: Double,
    val z: Double,
) {
    fun distanceTo(other: FloorPoint): Double = hypot(other.x - x, other.z - z)
}

/** A straight wall from the floor up. [thicknessMeters] is null when the scan does not measure it. */
data class Wall(
    val id: String,
    val start: FloorPoint,
    val end: FloorPoint,
    val heightMeters: Double,
    val thicknessMeters: Double? = null,
) {
    init {
        requireId(id)
        requireCoordinates(start)
        requireCoordinates(end)
        require(start != end) { "A wall has zero length" }
        requireSize(heightMeters, MAX_VERTICAL_SIZE)
        thicknessMeters?.let { requireSize(it, MAX_THICKNESS) }
    }

    val lengthMeters: Double get() = start.distanceTo(end)
}

enum class OpeningType {
    DOOR,
    WINDOW,

    /** A passage without a door. */
    OPENING,
}

/**
 * An opening in the wall [wallId]. An automatic scan may give openings that overlap or go past the end of the wall.
 */
data class Opening(
    val id: String,
    val wallId: String,
    val type: OpeningType,
    /** Along the wall from its start to the middle of the opening. */
    val offsetMeters: Double,
    val widthMeters: Double,
    /** Null when the scan has not measured it. */
    val heightMeters: Double?,
    /** From the floor to the bottom of the opening. */
    val sillHeightMeters: Double = 0.0,
) {
    init {
        requireId(id)
        requireId(wallId)
        require(offsetMeters in 0.0..MAX_OFFSET) { "Opening offset $offsetMeters" }
        requireSize(widthMeters, MAX_HORIZONTAL_SIZE)
        heightMeters?.let { requireSize(it, MAX_VERTICAL_SIZE) }
        require(sillHeightMeters in 0.0..MAX_VERTICAL_SIZE) { "Sill height $sillHeightMeters" }
    }
}

enum class RoomObjectCategory {
    BATHTUB,
    BED,
    CHAIR,
    DISHWASHER,
    FIREPLACE,
    OVEN,
    REFRIGERATOR,
    SINK,
    SOFA,
    STAIRS,
    STORAGE,
    STOVE,
    TABLE,
    TELEVISION,
    TOILET,
    WASHER_DRYER,
    OTHER,
}

/** A recognized object, from above a rectangle [widthMeters] x [depthMeters] with the middle at [position]. */
data class RoomObject(
    val id: String,
    val category: RoomObjectCategory,
    val position: FloorPoint,
    /** Around the vertical axis, counterclockwise from above; at 0 the width goes along X. */
    val rotationRadians: Double,
    val widthMeters: Double,
    val depthMeters: Double,
    val heightMeters: Double,
) {
    init {
        requireId(id)
        requireCoordinates(position)
        require(rotationRadians in -MAX_ROTATION..MAX_ROTATION) { "Object rotation $rotationRadians" }
        requireSize(widthMeters, MAX_HORIZONTAL_SIZE)
        requireSize(depthMeters, MAX_HORIZONTAL_SIZE)
        requireSize(heightMeters, MAX_VERTICAL_SIZE)
    }
}

// The ranges are false for NaN too.

private fun requireId(id: String) = require(UUID_PATTERN.matches(id)) { "An id is not a lowercase UUID" }

private fun requireCoordinates(point: FloorPoint) =
    require(point.x in -MAX_COORDINATE..MAX_COORDINATE && point.z in -MAX_COORDINATE..MAX_COORDINATE) {
        "A point is too far"
    }

private fun requireSize(
    size: Double,
    max: Double,
) = require(size > 0 && size <= max) { "Size $size is not in 0..$max" }

private val UUID_PATTERN = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
internal const val MAX_COORDINATE = 100.0
private const val MAX_HORIZONTAL_SIZE = 100.0
private const val MAX_VERTICAL_SIZE = 20.0
private const val MAX_THICKNESS = 2.0
private const val MAX_OFFSET = 283.0
private const val MAX_ROTATION = 3.1416
