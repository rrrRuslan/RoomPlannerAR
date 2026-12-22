package com.roomplannerar.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** Spacing grid of 4 (docs/design/README.md, "Відступи"). */
object Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp
}

/** Collapsed top app bar height (docs/design/README.md); the connection banner sits below it. */
val TopBarHeight = 56.dp

/** Minimal touch target (48dp). */
val MinTouchTarget = 48.dp

internal val AppShapes =
    Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(28.dp),
        extraLarge = RoundedCornerShape(48.dp),
    )
