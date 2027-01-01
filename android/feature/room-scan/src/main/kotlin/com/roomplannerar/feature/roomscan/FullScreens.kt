package com.roomplannerar.feature.roomscan

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.ui.MessageState
import com.roomplannerar.core.ui.R as CoreUiR

private val SpinnerSize = 32.dp

/** An opaque screen over the camera: "Starting" and "Processing scan". */
@Composable
internal fun WaitingScreen(
    @StringRes text: Int,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(Modifier.size(SpinnerSize), color = AppTheme.extraColors.textAction)
        Text(
            stringResource(text),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

/** The ends of a scan that gave nothing. */
internal enum class ScanFailure(
    @StringRes val title: Int,
    @StringRes val message: Int,
    @StringRes val actionLabel: Int,
    val action: RoomScanAction,
) {
    NotStarted(
        R.string.room_scan_start_failed_title,
        R.string.room_scan_start_failed_message,
        CoreUiR.string.core_ui_retry,
        RoomScanAction.Retry,
    ),
    Interrupted(
        R.string.room_scan_interrupted_title,
        R.string.room_scan_interrupted_message,
        R.string.room_scan_restart,
        RoomScanAction.Restart,
    ),
    NotProcessed(
        R.string.room_scan_processing_failed_title,
        R.string.room_scan_processing_failed_message,
        R.string.room_scan_restart,
        RoomScanAction.Restart,
    ),
}

@Composable
internal fun FailureScreen(
    failure: ScanFailure,
    onAction: (RoomScanAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(failure) {
        // After the first layout: a node that is not placed yet cannot take the focus.
        withFrameNanos { }
        focus.requestFocus()
    }
    MessageState(
        title = stringResource(failure.title),
        message = stringResource(failure.message),
        actionLabel = stringResource(failure.actionLabel),
        onAction = { onAction(failure.action) },
        secondaryActionLabel = stringResource(R.string.room_scan_close),
        onSecondaryAction = { onAction(RoomScanAction.Back) },
        iconRes = CoreUiR.drawable.ic_warning,
        iconTint = MaterialTheme.colorScheme.error,
        titleModifier =
            Modifier.focusRequester(focus).focusable().semantics { liveRegion = LiveRegionMode.Polite },
        modifier = modifier.background(MaterialTheme.colorScheme.background).safeDrawingPadding(),
    )
}
