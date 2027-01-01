package com.roomplannerar.core.ar.placement

import com.roomplannerar.core.ar.setup.CameraPose
import com.roomplannerar.core.ar.setup.Vector3
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A point of the AR view: from -1 to 1, [x] to the right and [y] up, the centre is 0, 0. */
internal data class ViewPoint(
    val x: Double,
    val y: Double,
) {
    operator fun plus(other: ViewPoint) = ViewPoint(x + other.x, y + other.y)

    operator fun minus(other: ViewPoint) = ViewPoint(x - other.x, y - other.y)
}

internal data class Ray(
    val origin: Vector3,
    val direction: Vector3,
) {
    fun at(distance: Double) = origin + direction * distance
}

/** The camera with its lens. The numbers of the lens are the elements 0, 5, 8 and 9 of an OpenGL projection matrix. */
internal class CameraView(
    val pose: CameraPose,
    private val scaleX: Double,
    private val scaleY: Double,
    private val shiftX: Double = 0.0,
    private val shiftY: Double = 0.0,
) {
    private val right = pose.forward.cross(pose.up)

    fun ray(point: ViewPoint) =
        Ray(
            pose.position,
            (
                pose.forward +
                    right * ((point.x + shiftX) / scaleX) +
                    pose.up * ((point.y + shiftY) / scaleY)
            ).normalized(),
        )

    /** Where [position] is in the view, also past its edges, or null when it is behind the camera. */
    fun point(position: Vector3): ViewPoint? {
        val offset = position - pose.position
        val depth = offset.dot(pose.forward)
        if (depth < NEAR) return null
        return ViewPoint(
            offset.dot(right) / depth * scaleX - shiftX,
            offset.dot(pose.up) / depth * scaleY - shiftY,
        )
    }

    private companion object {
        const val NEAR = 0.05
    }
}

/**
 * A part of a real surface. [outline] is a polygon along the axes [xAxis] and [zAxis] from [center]; [width] and
 * [length] are its size along them. [source] is the plane of the AR engine.
 */
internal class SurfacePlane(
    val type: PlacementSurface,
    val center: Vector3,
    val xAxis: Vector3,
    val zAxis: Vector3,
    val width: Double,
    val length: Double,
    val outline: List<Pair<Double, Double>>,
    val source: Any? = null,
) {
    val normal = zAxis.cross(xAxis)

    val isLargeEnough get() = min(width, length) >= MIN_SIDE

    /** The distance along [ray], or null when it misses. Floors count only from above and ceilings from below. */
    fun distance(ray: Ray): Double? {
        val towards = ray.direction.dot(normal)
        val isVisible = if (type == PlacementSurface.WALL) abs(towards) > PARALLEL else towards < -PARALLEL
        if (!isVisible) return null
        val distance = (center - ray.origin).dot(normal) / towards
        val offset = ray.at(distance) - center
        return distance.takeIf { it > 0 && contains(offset.dot(xAxis), offset.dot(zAxis)) }
    }

    private fun contains(
        x: Double,
        z: Double,
    ): Boolean {
        var isInside = false
        outline.forEachIndexed { index, (x1, z1) ->
            val (x2, z2) = outline[(index + 1) % outline.size]
            if ((z1 > z) != (z2 > z) && x < (x2 - x1) * (z - z1) / (z2 - z1) + x1) isInside = !isInside
        }
        return isInside
    }

    private companion object {
        /** `ar-placement`, "Placement reticle". */
        const val MIN_SIDE = 0.4
        const val PARALLEL = 1e-3
    }
}

/** Where a ray meets [plane]; [normal] looks to the camera. */
internal class SurfaceHit(
    val plane: SurfacePlane,
    val point: Vector3,
    val normal: Vector3,
) {
    /**
     * The AR engine sees one floor as a few overlapping planes that join later, so surfaces are the same when they
     * continue each other, not when they are the same plane.
     */
    fun continues(other: SurfaceHit) =
        plane.type == other.plane.type &&
            normal.dot(other.normal) > SAME_DIRECTION &&
            abs((point - other.point).dot(other.normal)) < SAME_LEVEL

    private companion object {
        const val SAME_DIRECTION = 0.95
        const val SAME_LEVEL = 0.05
    }
}

/** The nearest surface of any type: a wall hides the floor behind it. */
internal fun List<SurfacePlane>.hit(ray: Ray): SurfaceHit? {
    val (plane, distance) =
        mapNotNull { plane -> plane.distance(ray)?.let { plane to it } }.minByOrNull { it.second } ?: return null
    val isSeenFromBehind = ray.direction.dot(plane.normal) > 0
    return SurfaceHit(plane, ray.at(distance), if (isSeenFromBehind) plane.normal * -1.0 else plane.normal)
}

/** The bounding box of a model file: its [center] from the pivot and a half of its size. */
internal data class ItemBox(
    val center: Vector3,
    val halfSize: Vector3,
) {
    /** The distance along [ray] to the box of an item at [pose], or null when it misses. */
    fun distance(
        ray: Ray,
        pose: ItemPose,
    ): Double? {
        val origin = (ray.origin - pose.position).turned(-pose.yawDegrees) - center
        val direction = ray.direction.turned(-pose.yawDegrees)
        var near = 0.0
        var far = Double.MAX_VALUE
        listOf(
            Triple(origin.x, direction.x, halfSize.x),
            Triple(origin.y, direction.y, halfSize.y),
            Triple(origin.z, direction.z, halfSize.z),
        ).forEach { (from, along, half) ->
            if (along == 0.0) {
                if (abs(from) > half) return null
            } else {
                val a = (-half - from) / along
                val b = (half - from) / along
                near = maxOf(near, min(a, b))
                far = minOf(far, maxOf(a, b))
            }
        }
        return near.takeIf { it <= far }
    }
}

internal fun Vector3.cross(other: Vector3) =
    Vector3(y * other.z - z * other.y, z * other.x - x * other.z, x * other.y - y * other.x)

internal fun Vector3.normalized() = this * (1 / sqrt(dot(this)))

/** Counterclockwise from above, like [ItemPose.yawDegrees]. */
internal fun Vector3.turned(yawDegrees: Double): Vector3 {
    val angle = Math.toRadians(yawDegrees)
    return Vector3(x * cos(angle) + z * sin(angle), y, z * cos(angle) - x * sin(angle))
}

/** The [ItemPose.yawDegrees] of a model whose front looks along this direction. */
internal fun Vector3.toYawDegrees() = Math.toDegrees(atan2(x, z))
