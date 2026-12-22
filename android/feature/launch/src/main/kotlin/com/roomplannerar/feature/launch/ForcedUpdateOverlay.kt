package com.roomplannerar.feature.launch

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roomplannerar.core.ui.banner.rememberReduceMotion

private const val FADE_MILLIS = 200

/**
 * Blocking screen over the whole app, also in the middle of a session (design.md, section 6). It appears when the
 * current configuration requires an update and no feature is busy, and closes if a fresh configuration lifts it.
 * Put it above the navigator and below the connection banner.
 */
@Composable
fun ForcedUpdateOverlay(
    modifier: Modifier = Modifier,
) {
    val viewModel: ForcedUpdateViewModel = hiltViewModel()
    val blocking by viewModel.blocking.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val storeNotOpened = stringResource(R.string.launch_store_not_opened)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { snackbar.showSnackbar(storeNotOpened, duration = SnackbarDuration.Short) }
    }
    ForcedUpdateOverlayContent(blocking, viewModel::onUpdate, snackbar, modifier)
}

/** Stateless part of [ForcedUpdateOverlay]. */
@Composable
fun ForcedUpdateOverlayContent(
    blocking: Boolean,
    onUpdate: () -> Unit,
    snackbar: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = rememberReduceMotion()
    AnimatedVisibility(
        visible = blocking,
        enter = fadeIn(if (reduceMotion) snap() else tween(FADE_MILLIS)),
        exit = fadeOut(if (reduceMotion) snap() else tween(FADE_MILLIS)),
        modifier = modifier,
    ) {
        // Back does nothing; touches never reach the screens below.
        BackHandler { }
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        ) {
            ForcedUpdateScreen(onUpdate)
            LaunchSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
    }
}
