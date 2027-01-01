package com.roomplannerar.feature.arsession

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.roomplannerar.core.ar.view.ArSessionView
import com.roomplannerar.core.data.catalog.ModelInsertionTarget
import com.roomplannerar.feature.arsession.editor.ArEditorAction
import com.roomplannerar.feature.arsession.editor.EditorPanel

/**
 * The AR screen of a new design; it needs the whole window, under the system bars. [onExit] leads to the main
 * screen.
 *
 * [catalog] is shown over the editor, not as another destination: the camera view has to stay in the composition,
 * or ARCore starts a new session and every model is gone.
 */
@Composable
fun ArSessionRoute(
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ArSessionViewModel = hiltViewModel(),
    catalog: @Composable (target: ModelInsertionTarget, onClose: () -> Unit) -> Unit = { _, _ -> },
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
    Box(modifier) {
        ArSessionScreen(
            uiState = uiState,
            onAction = { action ->
                if (action == ArSessionAction.Cancel || action == ArSessionAction.Close) {
                    onExit()
                } else {
                    viewModel.onAction(action)
                }
            },
            editor = editor,
            onEditorAction = viewModel.editor::onAction,
            startView = viewModel.session::startViewSnapshot,
            covered = editor.catalogOpen,
            // Also keeps the screen on and pauses the camera in the background.
            camera = { ArSessionView(viewModel.session, Modifier.fillMaxSize()) },
        )
        if (editor.catalogOpen) {
            val close = { viewModel.editor.onAction(ArEditorAction.CatalogClosed) }
            val target = remember(viewModel) { ModelInsertionTarget(viewModel.editor::insert) }
            CatalogOverlay(close) { catalog(target, close) }
        }
    }
}

/**
 * The catalog over the whole screen, inside the system bars. It has its own store of view models, so that closing it
 * ends them as leaving a destination does.
 */
@Composable
private fun CatalogOverlay(
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val owner =
        remember {
            object : ViewModelStoreOwner {
                override val viewModelStore = ViewModelStore()
            }
        }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    // Before the content, whose own handlers go first.
    BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
        }
    }
}
