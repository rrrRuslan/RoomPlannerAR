package com.roomplannerar.feature.roomscan

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.scan.OpeningProblem
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanSheet(
    onAction: (RoomScanAction) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = { onAction(RoomScanAction.Back) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = bottomPanelShape(),
        containerColor = AppTheme.extraColors.surfaceElevated,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = MaterialTheme.colorScheme.scrim,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.lg),
            content = content,
        )
    }
}

/** "Add opening": what to mark. */
@Composable
internal fun OpeningTypeSheet(onAction: (RoomScanAction) -> Unit) {
    ScanSheet(onAction) {
        OpeningType.entries.forEach { type ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onAction(OpeningAction.Choose(type)) }
                    .heightIn(min = MinTouchTarget)
                    .padding(vertical = Spacing.md),
                Alignment.CenterStart,
            ) {
                Text(stringResource(type.label()), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** The sizes of an opening (room-scan.md, 4.3). */
@Composable
internal fun OpeningSheet(
    opening: OpeningInput,
    onAction: (RoomScanAction) -> Unit,
) {
    ScanSheet(onAction) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(
                stringResource(opening.type.label()),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            val isError = opening.problem != null
            LengthField(
                name = R.string.room_scan_width,
                input = opening.width,
                onChange = { onAction(OpeningAction.Change(opening.copy(width = it))) },
                isError = isError,
                imeAction = ImeAction.Next,
            )
            LengthField(
                name = R.string.room_scan_height,
                input = opening.height,
                onChange = { onAction(OpeningAction.Change(opening.copy(height = it))) },
                isError = isError,
                imeAction = if (opening.sill == null) ImeAction.Done else ImeAction.Next,
            )
            if (opening.sill != null) {
                LengthField(
                    name = R.string.room_scan_sill_height,
                    input = opening.sill,
                    onChange = { onAction(OpeningAction.Change(opening.copy(sill = it))) },
                    isError = isError,
                )
            }
            FieldError(opening.problem?.let { stringResource(it.text()) })
            ButtonPair(
                secondary = {
                    WideButton(stringResource(R.string.room_scan_cancel), { onAction(RoomScanAction.Back) }, it, false)
                },
                primary = { WideButton(stringResource(R.string.room_scan_save), { onAction(OpeningAction.Save) }, it) },
            )
            if (!opening.isNew) {
                TextButton(
                    onClick = { onAction(OpeningAction.Delete) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
                ) {
                    Text(
                        stringResource(R.string.room_scan_delete),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

@StringRes
private fun OpeningProblem.text(): Int =
    when (this) {
        OpeningProblem.WRONG_SIZE -> R.string.room_scan_opening_wrong_size
        OpeningProblem.DOES_NOT_FIT_WALL -> R.string.room_scan_opening_does_not_fit
        OpeningProblem.TALLER_THAN_WALLS -> R.string.room_scan_opening_too_tall
        OpeningProblem.OVERLAPS -> R.string.room_scan_opening_overlaps
    }
