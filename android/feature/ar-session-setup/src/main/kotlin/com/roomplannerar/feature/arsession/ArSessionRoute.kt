package com.roomplannerar.feature.arsession

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** The AR screen of a new design. [onExit] leads to the main screen; [camera] is the view of the session. */
@Composable
fun ArSessionRoute(
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    camera: @Composable () -> Unit = {},
    viewModel: ArSessionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ArSessionScreen(
        uiState = uiState,
        onAction = { action ->
            if (action == ArSessionAction.Cancel || action == ArSessionAction.Close) {
                onExit()
            } else {
                viewModel.onAction(action)
            }
        },
        modifier = modifier,
        camera = camera,
    )
}
