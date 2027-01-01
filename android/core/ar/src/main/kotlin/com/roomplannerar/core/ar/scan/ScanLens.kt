package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.setup.CameraPose
import com.roomplannerar.core.ar.setup.Vector3

/** A point of the AR view: from -1 to 1, [x] to the right and [y] up, the centre is 0, 0. */
internal data class ScreenPoint(
    val x: Double,
    val y: Double,
)

internal data class ScreenLine(
    val from: ScreenPoint,
    val to: ScreenPoint,
) {
    val middle get() = ScreenPoint((from.x + to.x) / 2, (from.y + to.y) / 2)
}

/**
 * Where the points of the room are in the AR view. The numbers of the lens are the elements 0, 5, 8 and 9 of an OpenGL
 * projection matrix.
 */
internal class ScanLens(
    private val camera: CameraPose,
    private val scaleX: Double,
    private val scaleY: Double,
    private val shiftX: Double = 0.0,
    private val shiftY: Double = 0.0,
) {
    val position get() = camera.position
    private val right = camera.forward.cross(camera.up)

    /** Null outside the view. */
    fun point(position: Vector3): ScreenPoint? =
        seen(position)
            .takeIf { it.z >= NEAR }
            ?.let(::project)
            ?.takeIf { it.x in -1.0..1.0 && it.y in -1.0..1.0 }

    /** The part inside the view, or null. */
    fun line(
        from: Vector3,
        to: Vector3,
    ): ScreenLine? {
        val a = seen(from)
        val b = seen(to)
        if (maxOf(a.z, b.z) < NEAR) return null
        return ScreenLine(project(a.before(b)), project(b.before(a))).clipped()
    }

    /** [Vector3.z] is the distance in front of the phone. */
    private fun seen(position: Vector3): Vector3 {
        val offset = position - camera.position
        return Vector3(offset.dot(right), offset.dot(camera.up), offset.dot(camera.forward))
    }

    /** The point itself, or the one on the way to [other] that is just in front of the phone. */
    private fun Vector3.before(other: Vector3) =
        if (z >= NEAR) this else this + (other - this) * ((NEAR - z) / (other.z - z))

    private fun project(seen: Vector3) =
        ScreenPoint(seen.x / seen.z * scaleX - shiftX, seen.y / seen.z * scaleY - shiftY)

    private companion object {
        const val NEAR = 0.05
    }
}

/** Cuts off what is outside the view, edge by edge (Liang-Barsky). */
private fun ScreenLine.clipped(): ScreenLine? {
    val dx = to.x - from.x
    val dy = to.y - from.y
    var start = 0.0
    var end = 1.0
    // How fast the line goes out over each edge, and how far inside it starts.
    listOf(-dx to from.x + 1, dx to 1 - from.x, -dy to from.y + 1, dy to 1 - from.y).forEach { (speed, inside) ->
        when {
            speed < 0 -> start = maxOf(start, inside / speed)
            speed > 0 -> end = minOf(end, inside / speed)
            inside < 0 -> end = -1.0
        }
    }

    fun at(share: Double) = ScreenPoint(from.x + dx * share, from.y + dy * share)
    return if (start < end) ScreenLine(at(start), at(end)) else null
}

internal fun Vector3.cross(other: Vector3) =
    Vector3(y * other.z - z * other.y, z * other.x - x * other.z, x * other.y - y * other.x)
