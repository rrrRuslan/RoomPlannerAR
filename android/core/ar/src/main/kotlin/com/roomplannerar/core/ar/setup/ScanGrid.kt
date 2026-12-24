package com.roomplannerar.core.ar.setup

import kotlin.math.hypot

/** World coordinates in meters, right-handed, Y up (the world space of ARCore and ARKit). */
data class Vector3(
    val x: Double,
    val y: Double,
    val z: Double,
) {
    operator fun plus(other: Vector3) = Vector3(x + other.x, y + other.y, z + other.z)

    operator fun minus(other: Vector3) = Vector3(x - other.x, y - other.y, z - other.z)

    operator fun times(factor: Double) = Vector3(x * factor, y * factor, z * factor)

    fun dot(other: Vector3) = x * other.x + y * other.y + z * other.z
}

/** The phone in world space: [forward] goes through the centre of the screen, [up] to its top edge (unit vectors). */
data class CameraPose(
    val position: Vector3,
    val forward: Vector3,
    val up: Vector3,
)

/** Parameters of the surroundings scan, from the old app (`add-ar-session-setup`, proposal.md). Lengths in meters. */
object ScanGridSpec {
    const val SIZE = 4.0
    const val DISTANCE = 2.5
    const val CENTER_BELOW_CAMERA = 0.5

    /** Half of the width of the trace that the centre of the screen leaves on the grid. */
    const val BRUSH_RADIUS = 4.0 / 15

    const val CELLS_PER_SIDE = 40

    /** Share of the covered cells that completes the scan and is shown as 100 %. */
    const val COMPLETE_COVERAGE = 0.97
}

/**
 * The vertical square in front of the user that the centre of the screen has to pass over.
 * [right] is horizontal, [normal] points back to the user.
 */
class ScanGrid private constructor(
    val center: Vector3,
    val right: Vector3,
    val normal: Vector3,
) {
    private val covered = BooleanArray(ScanGridSpec.CELLS_PER_SIDE * ScanGridSpec.CELLS_PER_SIDE)
    internal var coveredCount = 0
        private set

    /** From 0.0 to 1.0, never decreases; 1.0 is [ScanGridSpec.COMPLETE_COVERAGE] of the cells. */
    val progress: Double
        get() = (coveredCount / (covered.size * ScanGridSpec.COMPLETE_COVERAGE)).coerceAtMost(1.0)

    /** [column] counts to the right, [row] counts up from the bottom edge. */
    fun isCovered(
        column: Int,
        row: Int,
    ): Boolean = covered[row * ScanGridSpec.CELLS_PER_SIDE + column]

    /** Where the centre of the screen meets the grid, or null when it looks past the grid. */
    internal fun aim(camera: CameraPose): GridPoint? {
        val towards = camera.forward.dot(normal)
        // Parallel to the grid. Both sides count, as in the old app: the user may walk around it.
        if (towards in -PARALLEL..PARALLEL) return null
        val distance = (center - camera.position).dot(normal) / towards
        val offset = camera.position + camera.forward * distance - center
        val point = GridPoint(offset.dot(right), offset.y)
        val half = ScanGridSpec.SIZE / 2
        return point.takeIf { distance > 0 && it.x in -half..half && it.y in -half..half }
    }

    /** Marks the cells along the trace from the previous frame to this one, so quick moves leave no gaps. */
    internal fun cover(
        from: GridPoint,
        to: GridPoint,
    ) {
        for (index in covered.indices) {
            if (!covered[index] && distanceToSegment(cellCenter(index), from, to) <= ScanGridSpec.BRUSH_RADIUS) {
                covered[index] = true
                coveredCount++
            }
        }
    }

    private fun cellCenter(index: Int): GridPoint {
        fun center(cell: Int) = (cell + HALF) * ScanGridSpec.SIZE / ScanGridSpec.CELLS_PER_SIDE - ScanGridSpec.SIZE / 2
        return GridPoint(center(index % ScanGridSpec.CELLS_PER_SIDE), center(index / ScanGridSpec.CELLS_PER_SIDE))
    }

    internal companion object {
        private const val PARALLEL = 1e-6
        private const val ALMOST_VERTICAL = 0.1
        private const val HALF = 0.5

        /** Places the grid by where the phone is and looks now, not by where the session started. */
        fun inFrontOf(camera: CameraPose): ScanGrid {
            val heading = horizontalHeading(camera)
            return ScanGrid(
                center =
                    camera.position + heading * ScanGridSpec.DISTANCE -
                        Vector3(0.0, ScanGridSpec.CENTER_BELOW_CAMERA, 0.0),
                right = Vector3(-heading.z, 0.0, heading.x),
                normal = heading * -1.0,
            )
        }

        /**
         * The horizontal direction from the user into the room. When the phone looks almost straight down or up,
         * the forward direction says little, so the top edge of the screen decides.
         */
        private fun horizontalHeading(camera: CameraPose): Vector3 {
            val forward = camera.forward
            val direction = if (hypot(forward.x, forward.z) > ALMOST_VERTICAL) forward else camera.up * -forward.y
            val length = hypot(direction.x, direction.z)
            return Vector3(direction.x / length, 0.0, direction.z / length)
        }
    }
}

/** A point on the grid in meters from its centre: [x] to the right, [y] up. */
internal data class GridPoint(
    val x: Double,
    val y: Double,
)

private fun distanceToSegment(
    point: GridPoint,
    from: GridPoint,
    to: GridPoint,
): Double {
    val dx = to.x - from.x
    val dy = to.y - from.y
    val lengthSquared = dx * dx + dy * dy
    val along =
        if (lengthSquared == 0.0) {
            0.0
        } else {
            (((point.x - from.x) * dx + (point.y - from.y) * dy) / lengthSquared).coerceIn(0.0, 1.0)
        }
    return hypot(point.x - from.x - along * dx, point.y - from.y - along * dy)
}
