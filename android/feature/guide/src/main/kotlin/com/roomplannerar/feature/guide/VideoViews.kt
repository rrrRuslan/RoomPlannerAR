@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.roomplannerar.feature.guide

import android.view.LayoutInflater
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import androidx.media3.ui.PlayerControlView
import androidx.media3.ui.PlayerView
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import androidx.media3.ui.R as Media3R

/** The banner stands 72 dp under the safe area in full screen: 8 are the banner's own gap. */
private val FullScreenBannerInset = 64.dp

/** The picture in the window: the whole video, fitted, without the controls of the library. */
@Composable
internal fun InlineVideo(
    player: Player,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { LayoutInflater.from(it).inflate(R.layout.guide_video_view, null) as PlayerView },
        update = { it.player = player },
        onRelease = { it.player = null },
        modifier = modifier,
    )
}

/**
 * The full-screen player, upright like the whole app. "Back" and the button of the controls leave it; [picture] is the
 * video with the controls of the system library.
 */
@Composable
internal fun FullScreenVideo(
    onExit: () -> Unit,
    picture: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onExit)
    PublishTopBannerInset(FullScreenBannerInset, overMedia = true)
    HideSystemBars()
    Box(modifier.fillMaxSize().background(Color.Black)) { picture(Modifier.fillMaxSize()) }
}

/**
 * Play, pause, the seek bar, the time and the button that closes full screen. With [keepControls] (a screen reader,
 * a switch or a keyboard) they never hide.
 */
@Composable
internal fun ControlledVideo(
    player: Player,
    keepControls: Boolean,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { context ->
            PlayerView(context).apply {
                setShowPreviousButton(false)
                setShowNextButton(false)
                setShowRewindButton(false)
                setShowFastForwardButton(false)
                findViewById<View>(Media3R.id.exo_settings)?.visibility = View.GONE
                setFullscreenButtonClickListener { full -> if (!full) onExit() }
                setFullscreenButtonState(true)
            }
        },
        update = {
            it.player = player
            it.keepControls(keepControls)
        },
        onRelease = { it.player = null },
        modifier = modifier,
    )
}

internal fun PlayerView.keepControls(keep: Boolean) {
    controllerShowTimeoutMs = if (keep) 0 else PlayerControlView.DEFAULT_SHOW_TIMEOUT_MS
    controllerHideOnTouch = !keep
    if (keep) showController()
}

/** The status and navigation bars come back with a swipe, and for good on the way out. */
@Composable
private fun HideSystemBars() {
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}
