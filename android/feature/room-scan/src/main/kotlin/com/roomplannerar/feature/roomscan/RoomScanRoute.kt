package com.roomplannerar.feature.roomscan

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roomplannerar.core.ar.scan.RoomScanView
import com.roomplannerar.core.ar.scan.ScanLabels
import com.roomplannerar.core.designsystem.theme.AppTheme

/**
 * The scan of a room from the tips to the saved scan; it needs the whole window, under the system bars.
 *
 * Before it check the capability profile and the camera permission. Each callback leaves the screen and comes once:
 * [onExit] leads to the Scans tab, nothing was saved; [onSaved] to the plan of the saved scan, and "Back" from there
 * to the Scans tab, so the scan screen must go from the back stack in both cases. After process death [onExit] comes
 * at once.
 */
@Composable
fun RoomScanRoute(
    onExit: () -> Unit,
    onSaved: (scanId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoomScanViewModel = hiltViewModel(),
) {
    val exit by viewModel.exit.collectAsStateWithLifecycle()
    val currentOnExit by rememberUpdatedState(onExit)
    val currentOnSaved by rememberUpdatedState(onSaved)
    LaunchedEffect(exit) {
        when (val reason = exit) {
            null -> {}

            ScanExit.Discarded -> {
                currentOnExit()
            }

            is ScanExit.Saved -> {
                currentOnSaved(reason.scanId)
            }
        }
    }
    // The process was ended by the system: there is nothing to show.
    if (viewModel.isRestored) return

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lengths = rememberLengthFormat((uiState as? RoomScanUiState.Scanning)?.height?.units)
    val labels =
        ScanLabels(
            format = lengths::length,
            textStyle = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            background = AppTheme.extraColors.surfaceElevated,
        )
    RoomScanScreen(
        uiState = uiState,
        lengths = lengths,
        onAction = viewModel::onAction,
        modifier = modifier,
        // Also keeps the screen on, and the background interrupts the scan through it.
        camera = { RoomScanView(viewModel.scan, labels, Modifier.fillMaxSize()) },
    )
}
