package com.roomplannerar.feature.guide

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roomplannerar.core.ui.accessibility.rememberScreenReaderOn
import com.roomplannerar.feature.guide.player.Media3VideoPlayer

/** The player of a section. [onTopic] tells the menu where to put the focus of the screen reader afterwards. */
@Composable
internal fun PlayerRoute(
    viewModel: PlayerViewModel,
    onBack: () -> Unit,
    onTopic: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val gone by viewModel.gone.collectAsStateWithLifecycle()
    LaunchedEffect(gone) { if (gone) onBack() }
    val keep = playerEffects(viewModel)
    val now = state
    if (now == null) {
        // Never a bare screen: "Back" is there while the topics are read.
        GuideScaffold(stringResource(R.string.guide_title), onBack, Modifier.guideInsets()) {}
        return
    }
    LaunchedEffect(now.topic.id) { onTopic(now.topic.id) }
    val exo = (viewModel.player as? Media3VideoPlayer)?.exo
    if (now.fullScreen) {
        val exit = { viewModel.onAction(PlayerAction.ExitFullScreen) }
        FullScreenVideo(onExit = exit, picture = { modifier -> exo?.let { ControlledVideo(it, keep, exit, modifier) } })
    } else {
        PlayerScreen(
            uiState = now,
            onAction = { if (it == PlayerAction.Back) onBack() else viewModel.onAction(it) },
            video = { modifier -> exo?.let { InlineVideo(it, modifier) } },
            modifier = Modifier.fillMaxSize().guideInsets(),
        )
    }
}

/**
 * What every screen with a video does: nothing plays out of sight, the controls stay with a screen reader, a switch
 * or a keyboard, the screen stays on while the video plays. Returns whether the controls are kept.
 */
@Composable
internal fun playerEffects(viewModel: PlayerViewModel): Boolean {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // In the background, and on the way off the screen, nothing plays.
    LifecycleStartEffect(viewModel) {
        viewModel.onForeground(true)
        onStopOrDispose { viewModel.onForeground(false) }
    }
    val keep = rememberScreenReaderOn() || LocalInputModeManager.current.inputMode == InputMode.Keyboard
    LaunchedEffect(viewModel, keep) { viewModel.onKeepControls(keep) }
    KeepScreenOn(state?.video?.playing == true)
    return keep
}

/**
 * A flag of the window, not `View.keepScreenOn`: a view cleared while its window is out of sight (the app sent to the
 * background) leaves the flag on the window, and the screen then never turns off.
 */
@Composable
private fun KeepScreenOn(playing: Boolean) {
    val window = LocalActivity.current?.window
    DisposableEffect(window, playing) {
        if (playing) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}
