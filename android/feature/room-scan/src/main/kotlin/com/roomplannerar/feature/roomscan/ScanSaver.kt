package com.roomplannerar.feature.roomscan

import com.roomplannerar.core.ar.model.RoomModel

/**
 * Keeps a finished scan on the device; the app binds it with Hilt.
 *
 * The screen calls [saveScan] once at a time and not again after [SaveScanResult.Saved]. After a failure the user may
 * try again with the same model and maybe another name, so a failure must leave nothing behind. The call goes on in
 * the background and is cancelled only with the screen.
 */
fun interface ScanSaver {
    /**
     * [name] is trimmed and has 3 to 30 characters as the user sees them. `RoomModelJson` turns [model] into a file,
     * `drawRoomPlan` into a picture. Called on the main thread; must not throw, but an exception counts as
     * [SaveScanResult.Failed].
     */
    suspend fun saveScan(
        name: String,
        model: RoomModel,
    ): SaveScanResult
}

sealed interface SaveScanResult {
    /** [scanId] goes to `onSaved` of [RoomScanRoute]. */
    data class Saved(
        val scanId: String,
    ) : SaveScanResult

    data object NotEnoughStorage : SaveScanResult

    data object Failed : SaveScanResult
}
