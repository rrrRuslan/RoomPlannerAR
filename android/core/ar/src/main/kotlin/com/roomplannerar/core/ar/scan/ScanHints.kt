package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.session.ArTracking

/** What disturbs the scan. Give it every frame while the user aims, and [pause] it otherwise. */
internal class ScanHints {
    var hint = ScanHint.NONE
        private set

    private var shownAt = 0L

    /** The tracking was normal in this scan, so there is something to lose. */
    private var hasTracked = false
    private var limitedSince: Long? = null

    /** The tracking has been limited for so long that the scan has to stop. */
    var isTrackingLost = false
        private set

    /** [distance] from the phone to the point where the user aims, or null. */
    fun onFrame(
        timeMillis: Long,
        tracking: ArTracking,
        distance: Double?,
    ) {
        val isClose = distance != null && distance < RoomScanSpec.TOO_CLOSE
        val wanted = tracking.hint() ?: if (isClose) ScanHint.TOO_CLOSE else ScanHint.NONE
        if (wanted != hint && (wanted != ScanHint.NONE || timeMillis - shownAt >= RoomScanSpec.MIN_HINT_MILLIS)) {
            hint = wanted
            shownAt = timeMillis
        }
        if (tracking == ArTracking.NORMAL) {
            hasTracked = true
            limitedSince = null
        } else if (hasTracked) {
            val since = limitedSince ?: timeMillis
            limitedSince = since
            isTrackingLost = timeMillis - since >= RoomScanSpec.TRACKING_LOST_MILLIS
        }
    }

    /** The user does not aim now. */
    fun pause() {
        hint = ScanHint.NONE
        limitedSince = null
    }

    private fun ArTracking.hint() =
        when (this) {
            ArTracking.NORMAL -> null
            ArTracking.INSUFFICIENT_LIGHT -> ScanHint.LOW_LIGHT
            ArTracking.EXCESSIVE_MOTION -> ScanHint.FAST_MOTION
            ArTracking.INSUFFICIENT_FEATURES -> ScanHint.FEW_DETAILS
            ArTracking.INITIALIZING -> ScanHint.MOVE_SLOWLY
        }
}
