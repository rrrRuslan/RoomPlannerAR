package com.roomplannerar.core.ar.model

import kotlin.math.hypot

/**
 * Room plan produced by AR scanning, shared with the Flutter plugin `ar_bridge` (docs/PROJECT.md, 11.1).
 *
 * TODO(KAN-51): temporary model. Replace it with (or map it to) `contracts/room-model.schema.json` once the schema
 * is accepted, including the axis directions, curved walls and multi-room support. It is neutral to ADR-006: it
 * describes the result, not how the room was scanned or how a session is restored.
 *
 * Units are meters. Coordinates are relative to the floor plane: [FloorPoint] lies on the floor, heights are
 * measured up from it.
 */
data class RoomModel(
    val walls: List<Wall>,
    val openings: List<Opening> = emptyList(),
    val objects: List<RoomObject> = emptyList(),
) {
    init {
        val wallIds = walls.map { it.id }
        require(wallIds.toSet().size == wallIds.size) { "Wall ids must be unique" }
        openings.forEach { opening ->
            require(opening.wallId in wallIds) { "Opening ${opening.id} refers to unknown wall ${opening.wallId}" }
        }
    }
}

/** A point on the floor plane, in meters. */
data class FloorPoint(
    val x: Double,
    val z: Double,
)

/** A straight wall segment from [start] to [end]. RoomPlan has no wall thickness, so [thicknessMeters] is optional. */
data class Wall(
    val id: String,
    val start: FloorPoint,
    val end: FloorPoint,
    val heightMeters: Double,
    val thicknessMeters: Double? = null,
) {
    init {
        require(start != end) { "Wall $id has zero length" }
        require(heightMeters > 0) { "Wall $id height must be positive" }
        require(thicknessMeters == null || thicknessMeters > 0) { "Wall $id thickness must be positive" }
    }

    val lengthMeters: Double get() = hypot(end.x - start.x, end.z - start.z)
}

enum class OpeningType { DOOR, WINDOW, OPENING }

/** A door, window or open passage in the wall [wallId]; [offsetMeters] is from the wall start to the opening center. */
data class Opening(
    val id: String,
    val wallId: String,
    val type: OpeningType,
    val offsetMeters: Double,
    val widthMeters: Double,
    val heightMeters: Double,
    val sillHeightMeters: Double = 0.0,
) {
    init {
        require(widthMeters > 0 && heightMeters > 0) { "Opening $id size must be positive" }
        require(offsetMeters >= 0 && sillHeightMeters >= 0) { "Opening $id offset and sill height must be >= 0" }
    }
}

/** A detected or placed object; [rotationRadians] is around the vertical axis, [position] is its footprint center. */
data class RoomObject(
    val id: String,
    val category: String,
    val position: FloorPoint,
    val rotationRadians: Double,
    val widthMeters: Double,
    val depthMeters: Double,
    val heightMeters: Double,
) {
    init {
        require(widthMeters > 0 && depthMeters > 0 && heightMeters > 0) { "Object $id size must be positive" }
    }
}
