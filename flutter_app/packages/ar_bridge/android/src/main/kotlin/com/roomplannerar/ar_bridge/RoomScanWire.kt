package com.roomplannerar.ar_bridge

import com.roomplannerar.core.ar.model.RoomModelJson
import com.roomplannerar.core.ar.scan.RoomScanState
import com.roomplannerar.core.ar.scan.ScanHint
import com.roomplannerar.core.ar.scan.ScanOpening
import com.roomplannerar.core.ar.scan.ScanStep
import com.roomplannerar.core.ar.scan.WallHeight
import com.roomplannerar.core.ar.session.ArSessionError

/**
 * Parsed by `lib/src/room_scan_state.dart`; shared examples: `test/fixtures/guided_scan_states.json`. The model of a
 * scan by corners has a few KB, so it is written at once.
 */
internal fun RoomScanState.toWire(): Map<String, Any?> =
    when (this) {
        RoomScanState.Starting -> {
            mapOf("scan" to "starting")
        }

        is RoomScanState.Failed -> {
            mapOf("scan" to "startFailed", "error" to error.toScanWire())
        }

        RoomScanState.Tips -> {
            mapOf("scan" to "ready")
        }

        is RoomScanState.Scanning -> {
            toWire()
        }

        // android/core/ar does not tell the reason; it is only for the analytics.
        RoomScanState.Interrupted -> {
            mapOf("scan" to "interrupted", "trackingLost" to false)
        }

        is RoomScanState.Finished -> {
            mapOf("scan" to "completed", "model" to RoomModelJson.write(model))
        }

        RoomScanState.ProcessingFailed -> {
            mapOf("scan" to "processingFailed")
        }
    }

/** `NOT_ON_WALL` is `notOnWall` in Dart. */
internal val Enum<*>.wireName: String
    get() = name.lowercase().replace(Regex("_(.)")) { it.groupValues[1].uppercase() }

private fun RoomScanState.Scanning.toWire(): Map<String, Any?> =
    buildMap {
        put("scan", "running")
        put("capture", "guided")
        hint.toWire()?.let { put("hint", it) }
        put("step", step.toWire())
        put("cornerCount", cornerCount)
        put("wallLengths", wallLengthsMeters)
        put("wallHeight", wallHeight.toWire())
        put("openings", openings.map(ScanOpening::toWire))
    }

private fun ScanStep.toWire(): Map<String, Any> =
    when (this) {
        is ScanStep.Corners -> {
            mapOf("name" to "corners", "reticle" to reticle.wireName)
        }

        ScanStep.Outline -> {
            mapOf("name" to "outline")
        }

        is ScanStep.MarkingOpening -> {
            mapOf(
                "name" to "markingOpening",
                "type" to type.wireName,
                "isFirstCornerMarked" to isFirstCornerMarked,
                "isOnWall" to isOnWall,
            )
        }

        is ScanStep.EditingOpening -> {
            mapOf("name" to "editingOpening", "opening" to opening.toWire(), "isNew" to isNew)
        }
    }

private fun WallHeight.toWire(): Map<String, Any?> =
    mapOf("meters" to meters) + listOfNotNull(problem?.let { "problem" to it.wireName })

private fun ScanOpening.toWire(): Map<String, Any> =
    mapOf(
        "id" to id,
        "wallIndex" to wallIndex,
        "type" to type.wireName,
        "offset" to offsetMeters,
        "width" to widthMeters,
        "height" to heightMeters,
        "sillHeight" to sillHeightMeters,
    )

/** The names of iOS, where they come from RoomPlan. */
private fun ScanHint.toWire() =
    when (this) {
        ScanHint.NONE -> null
        ScanHint.LOW_LIGHT -> "lowLight"
        ScanHint.FAST_MOTION -> "fastMotion"
        ScanHint.FEW_DETAILS -> "lowTexture"
        ScanHint.TOO_CLOSE -> "tooClose"
        ScanHint.MOVE_SLOWLY -> "recoveringTracking"
    }

private fun ArSessionError.toScanWire() =
    when (this) {
        ArSessionError.CAMERA_UNAVAILABLE -> "cameraUnavailable"
        ArSessionError.CAMERA_PERMISSION_DENIED -> "cameraPermissionDenied"
        ArSessionError.AR_NOT_AVAILABLE -> "notSupported"
        ArSessionError.RUNTIME_FAILED, ArSessionError.UNKNOWN -> "unknown"
    }
