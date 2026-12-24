package com.roomplannerar.feature.arsession

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roomplannerar.core.ar.view.ArSessionView

/**
 * The AR screen of a new design; it needs the whole window, under the system bars. [onExit] leads to the main
 * screen.
 */
@Composable
fun ArSessionRoute(
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ArSessionViewModel = hiltViewModel(),
) {
    if (viewModel.isRestored) {
        LaunchedEffect(viewModel) { onExit() }
        return
    }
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
        // Also keeps the screen on and pauses the camera in the background.
        camera = { ArSessionView(viewModel.session, Modifier.fillMaxSize()) },
    )
}
