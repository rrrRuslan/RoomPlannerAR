package com.roomplannerar.feature.roomscan

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.scan.CornerReticle
import com.roomplannerar.core.ar.scan.RoomScanState
import com.roomplannerar.core.ar.scan.ScanHint
import com.roomplannerar.core.ar.scan.ScanStep
import com.roomplannerar.core.ui.text.safeString

/** One at a time: what has just happened, then what disturbs the camera, then what to do. */
@StringRes
internal fun RoomScanUiState.Scanning.message(): Int? = notice?.kind?.text() ?: scan.hint.text() ?: scan.step.text()

@StringRes
private fun ScanNotice.Kind.text(): Int =
    when (this) {
        ScanNotice.Kind.FIND_FLOOR -> R.string.room_scan_step_find_floor
        ScanNotice.Kind.AIM_AT_FLOOR -> R.string.room_scan_step_corner
        ScanNotice.Kind.THREE_CORNERS_NEEDED -> R.string.room_scan_error_three_corners
        ScanNotice.Kind.WALLS_CROSS_OR_SHORT -> R.string.room_scan_error_walls
        ScanNotice.Kind.NOT_ON_WALL -> R.string.room_scan_error_not_on_wall
        ScanNotice.Kind.OPENING_TOO_SMALL -> R.string.room_scan_error_opening_too_small
        ScanNotice.Kind.OPENINGS_REMOVED -> R.string.room_scan_openings_removed
    }

@StringRes
private fun ScanHint.text(): Int? =
    when (this) {
        ScanHint.NONE -> null
        ScanHint.LOW_LIGHT -> R.string.room_scan_hint_low_light
        ScanHint.FAST_MOTION -> R.string.room_scan_hint_fast
        ScanHint.FEW_DETAILS -> R.string.room_scan_hint_details
        ScanHint.TOO_CLOSE -> R.string.room_scan_hint_close
        ScanHint.MOVE_SLOWLY -> R.string.room_scan_hint_slowly
    }

@StringRes
private fun ScanStep.text(): Int? =
    when (this) {
        is ScanStep.Corners -> {
            when (reticle) {
                CornerReticle.NO_FLOOR -> R.string.room_scan_step_find_floor
                CornerReticle.OFF_FLOOR, CornerReticle.READY -> R.string.room_scan_step_corner
                CornerReticle.CLOSES_OUTLINE -> R.string.room_scan_step_close
            }
        }

        is ScanStep.MarkingOpening -> {
            if (isFirstCornerMarked) R.string.room_scan_step_opposite else type.firstCornerText()
        }

        ScanStep.Outline, is ScanStep.EditingOpening -> {
            null
        }
    }

@StringRes
private fun OpeningType.firstCornerText(): Int =
    when (this) {
        OpeningType.DOOR -> R.string.room_scan_step_door_first
        OpeningType.WINDOW -> R.string.room_scan_step_window_first
        OpeningType.OPENING -> R.string.room_scan_step_opening_first
    }

@StringRes
internal fun OpeningType.label(): Int =
    when (this) {
        OpeningType.DOOR -> R.string.room_scan_door
        OpeningType.WINDOW -> R.string.room_scan_window
        OpeningType.OPENING -> R.string.room_scan_opening
    }

/** Tells the screen reader what is otherwise seen in the camera only: the floor, the corners and the walls. */
@Composable
internal fun ScanAnnouncements(
    scan: RoomScanState.Scanning,
    lengths: LengthFormat,
) {
    val context = LocalContext.current
    var before by remember { mutableStateOf(scan) }
    var isFloorFound by remember { mutableStateOf(scan.cornerCount > 0) }
    var text by remember { mutableStateOf("") }
    LaunchedEffect(scan) {
        if (!isFloorFound && scan.hasFloor()) {
            isFloorFound = true
            text = context.safeString(R.string.room_scan_floor_found)
        }
        if (scan.cornerCount > before.cornerCount) text = context.cornerMarked(scan, lengths)
        before = scan
    }
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = text
        },
    )
}

private fun RoomScanState.Scanning.hasFloor() =
    (step as? ScanStep.Corners)?.let { it.reticle != CornerReticle.NO_FLOOR } == true

private fun Context.cornerMarked(
    scan: RoomScanState.Scanning,
    lengths: LengthFormat,
): String {
    val corner = safeString(R.string.room_scan_corner_marked, "${scan.cornerCount}")
    val wall = scan.wallLengthsMeters.lastOrNull() ?: return corner
    return "$corner. ${safeString(R.string.room_scan_wall_length, lengths.length(wall))}"
}
