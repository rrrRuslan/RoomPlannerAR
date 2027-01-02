package com.roomplannerar.feature.roomscan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.ar.scan.HeightProblem
import com.roomplannerar.core.ar.scan.ScanOpening
import com.roomplannerar.core.ar.scan.wallHeightLimits
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.text.safeStringResource

private const val PANEL_SHARE = 0.55f
private const val LARGE_PANEL_SHARE = 0.75f

/** Of the panel and the sheets: round at the top only. */
@Composable
internal fun bottomPanelShape() =
    MaterialTheme.shapes.large.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp))

/** The closed outline: the height, the openings and "Finish" (room-scan.md, 4.2). */
@Composable
internal fun OutlinePanel(
    state: RoomScanUiState.Scanning,
    lengths: LengthFormat,
    onAction: (RoomScanAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val share = if (isLargeLayout()) LARGE_PANEL_SHARE else PANEL_SHARE
    BoxWithConstraints(modifier, Alignment.BottomCenter) {
        val limit = maxHeight * share
        Surface(
            Modifier.fillMaxWidth(),
            shape = bottomPanelShape(),
            color = AppTheme.extraColors.surfaceElevated,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(
                Modifier
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                    ).heightIn(max = limit)
                    .padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                PanelTitle(onAction)
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Height(state, lengths, onAction)
                    state.scan.openings.forEach { OpeningRow(it, lengths, onAction) }
                    WideButton(
                        text = stringResource(R.string.room_scan_add_opening),
                        onClick = { onAction(OpeningAction.Add) },
                        isPrimary = false,
                    )
                }
                WideButton(
                    text = stringResource(R.string.room_scan_finish),
                    onClick = { onAction(RoomScanAction.Finish) },
                    enabled = state.scan.wallHeight.problem == null,
                )
            }
        }
    }
}

@Composable
private fun PanelTitle(onAction: (RoomScanAction) -> Unit) {
    val undoLabel = stringResource(R.string.room_scan_undo_corner)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = { onAction(RoomScanAction.Undo) },
            modifier = Modifier.heightIn(min = MinTouchTarget).semantics { contentDescription = undoLabel },
        ) {
            Text(
                stringResource(R.string.room_scan_undo),
                color = AppTheme.extraColors.textAction,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Text(
            stringResource(R.string.room_scan_outline_ready),
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun Height(
    state: RoomScanUiState.Scanning,
    lengths: LengthFormat,
    onAction: (RoomScanAction) -> Unit,
) {
    val problem = state.scan.wallHeight.problem
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        LengthField(
            name = R.string.room_scan_wall_height,
            input = state.height,
            onChange = { onAction(RoomScanAction.ChangeHeight(it)) },
            isError = problem != null,
        )
        FieldError(
            when (problem) {
                null -> null
                HeightProblem.OUT_OF_RANGE -> lengths.heightRange(state.height.units.wallHeightLimits)
                HeightProblem.LOWER_THAN_OPENING -> stringResource(R.string.room_scan_height_lower_than_openings)
            },
        )
    }
}

@Composable
private fun OpeningRow(
    opening: ScanOpening,
    lengths: LengthFormat,
    onAction: (RoomScanAction) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onAction(OpeningAction.Edit(opening.id)) }
            .heightIn(min = MinTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            safeStringResource(
                R.string.room_scan_opening_row,
                stringResource(opening.type.label()),
                lengths.size(opening.widthMeters, opening.heightMeters),
            ),
            Modifier.weight(1f).padding(vertical = Spacing.sm),
            style = MaterialTheme.typography.bodyLarge,
        )
        Icon(
            painterResource(R.drawable.scan_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
