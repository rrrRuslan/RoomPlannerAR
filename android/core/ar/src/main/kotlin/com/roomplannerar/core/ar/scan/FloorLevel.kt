package com.roomplannerar.core.ar.scan

import kotlin.math.abs

/** A horizontal surface that faces up, from the AR engine: its height in the world and its size in square meters. */
internal data class UpwardSurface(
    val height: Double,
    val area: Double,
)

/** Finds the floor among the horizontal surfaces: tables and beds are higher, reflections in the floor are lower. */
internal class FloorLevel {
    /** In the world of the AR session; null until the floor is found. */
    var height: Double? = null
        private set

    /** With [isFixed], when corners stand on the floor, it only follows small corrections. */
    fun update(
        cameraHeight: Double,
        surfaces: List<UpwardSurface>,
        isFixed: Boolean,
    ) {
        val current = height
        val candidates =
            surfaces.filter {
                it.area >= RoomScanSpec.MIN_FLOOR_AREA &&
                    cameraHeight - it.height >= RoomScanSpec.MIN_FLOOR_BELOW_CAMERA &&
                    (!isFixed || current == null || abs(it.height - current) <= RoomScanSpec.MAX_FLOOR_CHANGE)
            }
        val largest = candidates.maxOfOrNull { it.area } ?: return
        height = candidates.filter { it.area >= largest * RoomScanSpec.FLOOR_AREA_SHARE }.minOf { it.height }
    }

    fun clear() {
        height = null
    }
}
