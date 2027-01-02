package com.roomplannerar.core.ar.scan

import kotlin.math.floor
import kotlin.math.roundToLong

private const val METER = 10_000.0

/** A centimeter or an inch in 1/10000 m. */
private val LengthUnits.step get() = if (this == LengthUnits.METRIC) 100 else 254

private fun LengthUnits.toMeters(count: Long): Double = count * step / METER

private fun LengthUnits.count(meters: Double): Double = meters * METER / step

internal val LengthUnits.defaultHeight: Double
    get() =
        toMeters(
            if (this == LengthUnits.METRIC) {
                RoomScanSpec.METRIC_DEFAULT_HEIGHT
            } else {
                RoomScanSpec.IMPERIAL_DEFAULT_HEIGHT
            },
        )

/** To whole centimeters or inches, as the user sees it. */
internal fun LengthUnits.round(meters: Double): Double = toMeters(count(meters).roundToLong())

/** The same, but down when the nearest one is over [max]. */
internal fun LengthUnits.round(
    meters: Double,
    max: Double,
): Double = round(meters).takeIf { it <= max + RoomScanSpec.EPSILON } ?: toMeters(floor(count(max)).toLong())

private val LengthUnits.wallHeights
    get() = if (this == LengthUnits.METRIC) RoomScanSpec.METRIC_HEIGHTS else RoomScanSpec.IMPERIAL_HEIGHTS

/** The allowed heights of the walls, for the message of [HeightProblem.OUT_OF_RANGE]. */
val LengthUnits.wallHeightLimits: ClosedRange<Double>
    get() = toMeters(wallHeights.first)..toMeters(wallHeights.last)

internal fun LengthUnits.isWallHeight(meters: Double): Boolean =
    count(meters).roundToLong() in wallHeights
