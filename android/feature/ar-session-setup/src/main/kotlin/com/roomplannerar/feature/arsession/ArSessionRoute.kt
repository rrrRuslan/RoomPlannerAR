package com.roomplannerar.feature.arsession

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roomplannerar.core.ar.view.ArSessionView
import com.roomplannerar.feature.arsession.editor.EditorPanel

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
    val editor by viewModel.editor.uiState.collectAsStateWithLifecycle()
    if (editor.leave) LaunchedEffect(viewModel) { onExit() }
    val haptics = LocalHapticFeedback.current
    val selected = editor.panel == EditorPanel.Selected
    LaunchedEffect(selected) { if (selected) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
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
        editor = editor,
        onEditorAction = viewModel.editor::onAction,
        startView = viewModel.session::startViewSnapshot,
        // Also keeps the screen on and pauses the camera in the background.
        camera = { ArSessionView(viewModel.session, Modifier.fillMaxSize()) },
    )
}
