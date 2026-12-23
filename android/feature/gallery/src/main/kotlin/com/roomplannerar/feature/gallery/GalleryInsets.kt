package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import kotlin.math.max

// Both values change on every frame of a scroll or of the keyboard animation. They are read as late as possible, so
// that the whole screen is not recomposed with them.

/** The connection banner sits below the upper part as it is now; nothing is published before it is measured. */
@Composable
internal fun HeaderBannerInset(height: IntState) {
    if (height.intValue == 0) return
    PublishTopBannerInset(inset = with(LocalDensity.current) { height.intValue.toDp() })
}

/**
 * The bar stays under the keyboard; what scrolls ends above whichever of the two is higher. The values are read by
 * the layout, not by the composition.
 */
@Composable
internal fun rememberBottomPadding(barHeight: IntState): PaddingValues {
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime
    val navigation = WindowInsets.navigationBars
    return remember(density, keyboard, navigation, barHeight) {
        BottomPadding {
            with(density) {
                max(barHeight.intValue, keyboard.getBottom(this) - navigation.getBottom(this)).toDp()
            }
        }
    }
}

/** The same [side] on the left and the right, no top, and a bottom computed every time it is asked for. */
internal class BottomPadding(
    private val side: Dp = 0.dp,
    private val bottom: () -> Dp,
) : PaddingValues {
    override fun calculateBottomPadding(): Dp = bottom()

    override fun calculateTopPadding(): Dp = 0.dp

    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = side

    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = side
}
