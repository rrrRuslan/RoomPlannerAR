package com.roomplannerar.core.ui.banner

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Where the connection banner sits (docs/design/screens/connectivity-banners.md, "Розташування"):
 * banner top = safe area top + [inset] + 8dp. [inset] is the height of the screen's top controls below the safe area
 * (0 for a screen without a top bar; 56 for a collapsed top app bar; 64 for the scan/AR/player rows, which are
 * 8dp below the safe area and 56dp high). A screen publishes it with [PublishTopBannerInset].
 */
@Stable
class TopBannerInsetState {
    var inset: Dp by mutableStateOf(0.dp)
        internal set

    /** Camera/video screens: the banner uses the Dark palette regardless of the system theme. */
    var overMedia: Boolean by mutableStateOf(false)
        internal set
}

val LocalTopBannerInset = staticCompositionLocalOf<TopBannerInsetState?> { null }

/** Publishes the top controls height of the current screen; resets when the screen leaves the composition. */
@Composable
fun PublishTopBannerInset(
    inset: Dp,
    overMedia: Boolean = false,
) {
    val state = LocalTopBannerInset.current
    DisposableEffect(state, inset, overMedia) {
        state?.inset = inset
        state?.overMedia = overMedia
        onDispose {
            state?.inset = 0.dp
            state?.overMedia = false
        }
    }
}
