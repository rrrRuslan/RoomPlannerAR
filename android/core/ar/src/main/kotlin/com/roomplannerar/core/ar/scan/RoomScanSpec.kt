package com.roomplannerar.core.ar.scan

/** All thresholds of the guided scan, to tune them after the trials on a phone. Meters and milliseconds. */
internal object RoomScanSpec {
    /** Within it from the first corner the reticle snaps to it and closes the outline. */
    const val SNAP_TO_FIRST_CORNER = 0.20
    const val MIN_CORNERS = 3

    /** `room-scan`, "Guided corner capture on Android". */
    const val MIN_WALL_LENGTH = 0.10

    /** Walls that come this close to each other touch. */
    const val WALLS_TOUCH = 0.01

    /** Farther points are too inexact: from 1.4 m above the floor half a degree is 40 cm there. */
    const val MAX_AIM_DISTANCE = 8.0

    /** The reticle is the mean of its points for this time, so that a tap does not move it... */
    const val AIM_MILLIS = 300L

    /** ...but only of those as near as this, so that it does not lag behind a moving phone. */
    const val AIM_STEADY_RADIUS = 0.05

    /** The floor is at least this much lower than the phone; tables are higher. */
    const val MIN_FLOOR_BELOW_CAMERA = 0.7

    /** Square meters. */
    const val MIN_FLOOR_AREA = 0.25

    /** The floor is the lowest surface of at least this share of the largest one: small reflections lie lower. */
    const val FLOOR_AREA_SHARE = 0.2

    /** With a corner on it the floor may be corrected only by this much. */
    const val MAX_FLOOR_CHANGE = 0.10

    const val TOO_CLOSE = 0.3
    const val MIN_HINT_MILLIS = 1_000L

    /** Tracking that is limited for this long while the user aims is finally lost. */
    const val TRACKING_LOST_MILLIS = 15_000L

    const val MIN_OPENING_SIZE = 0.10

    /** Where the user may aim on a wall: a little below the floor line for the bottom of a door. */
    val AIM_HEIGHTS = -0.30..6.0

    /** Whole centimeters or inches, `room-scan`, "Wall height in guided capture". */
    val METRIC_HEIGHTS = 150L..600L
    val IMPERIAL_HEIGHTS = 59L..236L
    const val METRIC_DEFAULT_HEIGHT = 250L
    const val IMPERIAL_DEFAULT_HEIGHT = 96L

    /** For the sizes that differ only by the rounding of a Double. */
    const val EPSILON = 1e-6
}
