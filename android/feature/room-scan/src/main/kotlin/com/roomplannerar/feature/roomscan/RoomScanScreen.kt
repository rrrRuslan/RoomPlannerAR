package com.roomplannerar.feature.roomscan

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.roomplannerar.core.designsystem.theme.Spacing

private val ShadeExtra = 24.dp

/**
 * The scan of a room (room-scan.md). [camera] is the place for the camera picture with the reticle and the walls;
 * it is there until the preview.
 */
@Composable
fun RoomScanScreen(
    uiState: RoomScanUiState,
    lengths: LengthFormat,
    onAction: (RoomScanAction) -> Unit,
    modifier: Modifier = Modifier,
    camera: @Composable () -> Unit = {},
) {
    BackHandler { onAction(RoomScanAction.Back) }
    Box(modifier.fillMaxSize()) {
        if (uiState !is RoomScanUiState.Preview) {
            // Also under the opaque screens: it gets the first camera image, which ends "Starting".
            Box(Modifier.fillMaxSize().clearAndSetSemantics {}) { camera() }
        }
        when (uiState) {
            RoomScanUiState.Starting -> {
                StartingScreen(onAction)
            }

            RoomScanUiState.StartFailed -> {
                FailureScreen(ScanFailure.NotStarted, onAction)
            }

            RoomScanUiState.Tips -> {
                StatusBarShade()
                TipsScreen(onAction)
            }

            is RoomScanUiState.Scanning -> {
                StatusBarShade()
                ScanningScreen(uiState, lengths, onAction)
            }

            RoomScanUiState.Interrupted -> {
                FailureScreen(ScanFailure.Interrupted, onAction)
            }

            RoomScanUiState.Processing -> {
                WaitingScreen(R.string.room_scan_processing)
            }

            RoomScanUiState.ProcessingFailed -> {
                FailureScreen(ScanFailure.NotProcessed, onAction)
            }

            is RoomScanUiState.Preview -> {
                PreviewScreen(uiState, lengths, onAction)
            }
        }
    }
}

@Composable
private fun StartingScreen(onAction: (RoomScanAction) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        WaitingScreen(R.string.room_scan_starting)
        Pill(
            stringResource(R.string.room_scan_cancel),
            { onAction(RoomScanAction.Back) },
            Modifier
                .align(Alignment.BottomStart)
                .safeDrawingPadding()
                .padding(start = Spacing.lg, bottom = Spacing.sm),
        )
    }
}

/** Light status bar icons over the camera, and a shade under them. */
@Composable
private fun StatusBarShade() {
    val view = LocalView.current
    val window = LocalActivity.current?.window
    // Keyed by the whole configuration: on every change of it the activity sets the icons again, under this screen.
    val configuration = LocalConfiguration.current
    DisposableEffect(window, view, configuration) {
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.isAppearanceLightStatusBars = false
        // Back to what the theme of this moment asks for, not to what was there on entry.
        onDispose {
            val night = view.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            bars?.isAppearanceLightStatusBars = night != Configuration.UI_MODE_NIGHT_YES
        }
    }
    val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val shade = Brush.verticalGradient(listOf(MaterialTheme.colorScheme.scrim, Color.Transparent))
    Box(Modifier.fillMaxWidth().height(top + ShadeExtra).background(shade))
}
