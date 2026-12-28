package com.roomplannerar.feature.launch

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.rememberLifecycleOwner
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.banner.rememberReduceMotion

private const val FADE_MILLIS = 200

/**
 * Blocking screen over the whole app, also in the middle of a session (design.md, section 6). It appears when the
 * current configuration requires an update and no feature is busy, and closes if a fresh configuration lifts it.
 * [content] is the app below it (the navigator): while the screen is up it is removed from the accessibility tree
 * and from focus, so a screen reader or a keyboard reaches only the update screen, and its lifecycle goes no
 * higher than CREATED, so nothing under the screen plays, sounds or works as if it were seen. Put the connection banner
 * above the gate and provide `LocalTopBannerInset` around the gate, not only around [content]: the update screen
 * places its content below the banner.
 */
@Composable
fun ForcedUpdateGate(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val viewModel: ForcedUpdateViewModel = hiltViewModel()
    val blocking by viewModel.blocking.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val storeNotOpened = stringResource(R.string.launch_store_not_opened)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { snackbar.showSnackbar(storeNotOpened, duration = SnackbarDuration.Short) }
    }
    ForcedUpdateGateContent(blocking, viewModel::onUpdate, snackbar, modifier, content)
}

/** Stateless part of [ForcedUpdateGate]. */
@Composable
fun ForcedUpdateGateContent(
    blocking: Boolean,
    onUpdate: () -> Unit,
    snackbar: SnackbarHostState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier) {
        val hidden =
            if (blocking) Modifier.clearAndSetSemantics { }.focusProperties { canFocus = false } else Modifier
        // Always the same child owner, only its ceiling changes: the content is not built anew.
        val below = rememberLifecycleOwner(if (blocking) Lifecycle.State.CREATED else Lifecycle.State.RESUMED)
        Box(Modifier.fillMaxSize().then(hidden)) {
            CompositionLocalProvider(LocalLifecycleOwner provides below) { content() }
        }
        ForcedUpdateOverlayContent(blocking, onUpdate, snackbar)
    }
}

/** The blocking layer itself; it takes the focus when it appears. */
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
        // No top bar here: the connection banner must not keep the inset of the screen underneath.
        PublishTopBannerInset(inset = 0.dp)
        // Back does nothing; touches never reach the screens below.
        BackHandler { }
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            // After the first layout: a node that is not placed yet cannot take the focus.
            withFrameNanos { }
            focus.requestFocus()
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .focusRequester(focus)
                .focusable(),
        ) {
            ForcedUpdateScreen(onUpdate)
            LaunchSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
    }
}
