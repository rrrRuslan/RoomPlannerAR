package com.roomplannerar.feature.launch

/** Timings of the splash. Kept in one place: two of them wait for a decision of the tech lead. */
object SplashTiming {
    const val REDUCE_MOTION_MILLIS = 2_500
    const val FADE_MILLIS = 300

    /** Static screen when the animation cannot be played (launch.md, section 1). */
    const val STATIC_FALLBACK_MILLIS = 1_500

    /**
     * Whether the static fallback counts as a complete play on the first launch. Open question to the tech lead;
     * for now it does (the launch never stays "first" because of a broken animation).
     */
    const val FALLBACK_COUNTS_AS_FULL_PLAY = true
}
