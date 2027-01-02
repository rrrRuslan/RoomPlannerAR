package com.roomplannerar.feature.roomscan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.model.RoomModel
import com.roomplannerar.core.ar.model.ScanMode
import com.roomplannerar.core.ar.plan.RoomPlan
import com.roomplannerar.core.ar.plan.RoomPlanStyle
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.designsystem.theme.TopBarHeight
import com.roomplannerar.core.ui.accessibility.focusOnEntryForScreenReader
import com.roomplannerar.core.ui.text.safePluralStringResource
import com.roomplannerar.core.ui.text.safeStringResource

/** "Scan preview": the plan from above (room-scan.md, 7). */
@Composable
internal fun PreviewScreen(
    state: RoomScanUiState.Preview,
    lengths: LengthFormat,
    onAction: (RoomScanAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PreviewTopBar(onAction)
        val description = state.model.description()
        RoomPlan(
            model = state.model,
            style =
                RoomPlanStyle(
                    wall = MaterialTheme.colorScheme.onSurface,
                    objectFill = MaterialTheme.colorScheme.secondary,
                    objectBorder = MaterialTheme.colorScheme.onSurfaceVariant,
                    length = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                ),
            formatLength = lengths::length,
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(Spacing.xl)
                    .semantics { contentDescription = description },
        )
        if (state.model.scanMode == ScanMode.GUIDED) {
            // One height for all walls.
            Text(
                safeStringResource(
                    R.string.room_scan_preview_height,
                    lengths.length(
                        state.model.walls
                            .first()
                            .heightMeters,
                    ),
                ),
                Modifier.padding(horizontal = Spacing.lg),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
        ButtonPair(
            secondary = {
                WideButton(stringResource(R.string.room_scan_restart), { onAction(RoomScanAction.Restart) }, it, false)
            },
            primary = { WideButton(stringResource(R.string.room_scan_done), { onAction(NameAction.Open) }, it) },
            modifier = Modifier.padding(Spacing.lg),
        )
    }
    state.naming?.let { NameDialog(it, onAction) }
    if (state.isDiscardAsked) {
        DiscardDialog(R.string.room_scan_discard_result, R.string.room_scan_cancel, onAction)
    }
}

@Composable
private fun PreviewTopBar(onAction: (RoomScanAction) -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = TopBarHeight).padding(horizontal = Spacing.xs)) {
        IconButton(onClick = { onAction(RoomScanAction.Back) }, Modifier.align(Alignment.CenterStart)) {
            Icon(
                painterResource(R.drawable.scan_close),
                contentDescription = stringResource(R.string.room_scan_close),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            stringResource(R.string.room_scan_preview_title),
            Modifier
                .align(Alignment.Center)
                .padding(horizontal = MinTouchTarget)
                .focusOnEntryForScreenReader()
                .semantics { heading() },
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RoomModel.description(): String {
    val doors = openings.count { it.type == OpeningType.DOOR }
    val windows = openings.count { it.type == OpeningType.WINDOW }
    return safeStringResource(
        R.string.room_scan_plan_description,
        safePluralStringResource(R.plurals.room_scan_plan_walls, walls.size, "${walls.size}"),
        safePluralStringResource(R.plurals.room_scan_plan_doors, doors, "$doors"),
        safePluralStringResource(R.plurals.room_scan_plan_windows, windows, "$windows"),
    )
}
