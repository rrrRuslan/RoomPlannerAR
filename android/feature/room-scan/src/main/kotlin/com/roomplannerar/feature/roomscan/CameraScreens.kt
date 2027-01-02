package com.roomplannerar.feature.roomscan

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.ar.scan.CornerReticle
import com.roomplannerar.core.ar.scan.ScanStep
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.accessibility.focusOnEntryForScreenReader
import kotlinx.coroutines.delay

private val CardMaxWidth = 360.dp
private val TipIcon = 24.dp
private const val NOTICE_MILLIS = 4_000L

/** The tips before the scan (room-scan.md, 2). */
@Composable
internal fun TipsScreen(
    onAction: (RoomScanAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(Spacing.lg), Alignment.Center) { TipsCard() }
        ButtonPair(
            secondary = {
                Box(it, Alignment.CenterStart) {
                    val cancel = stringResource(R.string.room_scan_cancel)
                    Pill(cancel, { onAction(RoomScanAction.Back) }, Modifier.pillWidth())
                }
            },
            primary = {
                Box(it, Alignment.CenterEnd) {
                    val start = stringResource(R.string.room_scan_start)
                    Pill(start, { onAction(RoomScanAction.Start) }, Modifier.pillWidth(), isPrimary = true)
                }
            },
            modifier = Modifier.padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.sm),
        )
    }
}

@Composable
private fun Modifier.pillWidth() = if (isLargeLayout()) fillMaxWidth() else this

@Composable
private fun TipsCard() {
    Surface(
        Modifier.widthIn(max = CardMaxWidth).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = cameraOverlay,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Text(
                stringResource(R.string.room_scan_tips_title),
                Modifier.focusOnEntryForScreenReader().semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Tip(R.drawable.scan_lightbulb, R.string.room_scan_tip_light)
            Tip(R.drawable.scan_walk, R.string.room_scan_tip_walk)
            Tip(R.drawable.scan_pin_drop, R.string.room_scan_tip_aim)
        }
    }
}

@Composable
private fun Tip(
    @DrawableRes icon: Int,
    @StringRes text: Int,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(TipIcon))
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
    }
}

/** The controls over the camera while the user scans (room-scan.md, 4). */
@Composable
internal fun ScanningScreen(
    state: RoomScanUiState.Scanning,
    lengths: LengthFormat,
    onAction: (RoomScanAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    NoticeTimer(state.notice, onAction)
    SnapFeedback((state.scan.step as? ScanStep.Corners)?.reticle)
    Box(modifier.fillMaxSize().semantics { isTraversalGroup = true }) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
            val closes = state.scan.step is ScanStep.MarkingOpening || state.scan.step is ScanStep.EditingOpening
            val label = if (closes) R.string.room_scan_cancel_opening else R.string.room_scan_cancel_scan
            RoundButton(R.drawable.scan_close, stringResource(label), { onAction(RoomScanAction.Back) })
            Spacer(Modifier.size(Spacing.sm))
            state.message()?.let { text ->
                val isReady = text == R.string.room_scan_step_close
                MessagePlate(
                    text = stringResource(text),
                    spoken = stringResource(if (isReady) R.string.room_scan_ready_to_close else text),
                )
            }
            ScanAnnouncements(state.scan, lengths)
            Spacer(Modifier.weight(1f))
            MarkControls(state.scan.step, state.scan.cornerCount, onAction)
        }
        if (state.scan.step == ScanStep.Outline || state.scan.step is ScanStep.EditingOpening) {
            OutlinePanel(state, lengths, onAction, Modifier.align(Alignment.BottomCenter))
        }
    }
    if (state.isChoosingOpening) OpeningTypeSheet(onAction)
    state.opening?.let { OpeningSheet(it, onAction) }
    if (state.isDiscardAsked) {
        DiscardDialog(R.string.room_scan_discard_corners, R.string.room_scan_keep_scanning, onAction)
    }
}

/** "Undo" and "+"; a scan that is closed needs neither. */
@Composable
private fun MarkControls(
    step: ScanStep,
    cornerCount: Int,
    onAction: (RoomScanAction) -> Unit,
) {
    val controls =
        when (step) {
            is ScanStep.Corners -> {
                val closes = step.reticle == CornerReticle.CLOSES_OUTLINE
                Controls(closes, closes || step.reticle == CornerReticle.READY, canUndo = cornerCount > 0)
            }

            is ScanStep.MarkingOpening -> {
                Controls(closes = false, isActive = step.isOnWall, canUndo = step.isFirstCornerMarked)
            }

            else -> {
                return
            }
        }
    // The screen reader meets "Undo" first.
    val undo: @Composable (Modifier) -> Unit = {
        if (controls.canUndo) {
            Pill(
                text = stringResource(R.string.room_scan_undo),
                onClick = { onAction(RoomScanAction.Undo) },
                modifier = it.semantics { traversalIndex = 1f },
                icon = R.drawable.scan_undo,
                label = stringResource(R.string.room_scan_undo_corner),
            )
        }
    }
    val mark: @Composable (Modifier) -> Unit = {
        MarkButton(
            icon = if (controls.closes) R.drawable.scan_check else R.drawable.scan_add,
            label =
                stringResource(
                    if (controls.closes) R.string.room_scan_close_room else R.string.room_scan_mark_corner,
                ),
            isActive = controls.isActive,
            onClick = { onAction(RoomScanAction.Mark) },
            modifier = it.semantics { traversalIndex = 2f },
        )
    }
    val group = Modifier.fillMaxWidth().semantics { isTraversalGroup = true }
    if (isLargeLayout()) {
        Column(group, Arrangement.spacedBy(Spacing.md), Alignment.CenterHorizontally) {
            mark(Modifier)
            undo(Modifier)
        }
    } else {
        Box(group) {
            mark(Modifier.align(Alignment.Center))
            undo(Modifier.align(Alignment.CenterStart))
        }
    }
}

private class Controls(
    val closes: Boolean,
    val isActive: Boolean,
    val canUndo: Boolean,
)

/** Takes the notice away after 4 s, or later when the settings of the phone ask for more time. */
@Composable
private fun NoticeTimer(
    notice: ScanNotice?,
    onAction: (RoomScanAction) -> Unit,
) {
    val accessibility = LocalAccessibilityManager.current
    val currentOnAction by rememberUpdatedState(onAction)
    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        delay(accessibility?.calculateRecommendedTimeoutMillis(NOTICE_MILLIS, containsText = true) ?: NOTICE_MILLIS)
        currentOnAction(RoomScanAction.NoticeShown(notice))
    }
}

/** The reticle has snapped to the first corner. */
@Composable
private fun SnapFeedback(reticle: CornerReticle?) {
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(reticle == CornerReticle.CLOSES_OUTLINE) {
        if (reticle == CornerReticle.CLOSES_OUTLINE) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}
