package com.roomplannerar.core.ui.banner

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
    private class Entry(
        val owner: Any,
        var inset: Dp,
        var overMedia: Boolean,
    )

    // Screens that publish at the same time (a navigation transition): the last published one wins.
    private val entries = mutableStateListOf<Entry>()
    private var baseInset: Dp by mutableStateOf(0.dp)
    private var baseOverMedia: Boolean by mutableStateOf(false)

    var inset: Dp
        get() = entries.lastOrNull()?.inset ?: baseInset
        internal set(value) {
            baseInset = value
        }

    /** Camera/video screens: the banner uses the Dark palette regardless of the system theme. */
    var overMedia: Boolean
        get() = entries.lastOrNull()?.overMedia ?: baseOverMedia
        internal set(value) {
            baseOverMedia = value
        }

    /**
     * Bottom edge of the visible connection banner, measured from the top of the window (0 when there is none).
     * Written by [ConnectionBannerHost]; launch screens use it to keep their content below the banner.
     */
    var bannerBottom: Dp by mutableStateOf(0.dp)
        internal set

    internal fun publish(
        owner: Any,
        inset: Dp,
        overMedia: Boolean,
    ) {
        val entry = entries.firstOrNull { it.owner === owner }
        if (entry == null) {
            entries += Entry(owner, inset, overMedia)
        } else if (entry.inset != inset || entry.overMedia != overMedia) {
            // Replace in place: a changed value of an older screen must not become the last one.
            entries[entries.indexOf(entry)] = Entry(owner, inset, overMedia)
        }
    }

    internal fun withdraw(owner: Any) {
        entries.removeAll { it.owner === owner }
    }
}

val LocalTopBannerInset = staticCompositionLocalOf<TopBannerInsetState?> { null }

/**
 * Publishes the top controls height of the current screen. The entry belongs to this call site: when the screen
 * leaves the composition only its own entry is removed, so during a transition the incoming screen keeps its value.
 */
@Composable
fun PublishTopBannerInset(
    inset: Dp,
    overMedia: Boolean = false,
) {
    val state = LocalTopBannerInset.current
    val owner = remember { Any() }
    SideEffect { state?.publish(owner, inset, overMedia) }
    DisposableEffect(state, owner) {
        onDispose { state?.withdraw(owner) }
    }
}
