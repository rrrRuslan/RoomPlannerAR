package com.roomplannerar.feature.launch

/** Timings of the splash (launch.md, section 1). */
object SplashTiming {
    const val REDUCE_MOTION_MILLIS = 2_500
    const val FADE_MILLIS = 300

    /** Static screen when the animation cannot be played; on the first launch it counts as a complete play. */
    const val STATIC_FALLBACK_MILLIS = 1_500
}
