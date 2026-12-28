package com.roomplannerar.core.ui.text

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.ceil

/** The text gets smaller by these steps, in percent, to keep its words whole. */
private val TextSteps = listOf(100, 95, 90, 85, 80)
private const val PERCENT = 100f

/**
 * Draws the texts inside smaller, by one of the steps 95, 90, 85 and 80 %, when their longest word is wider than the
 * place, so that the word is not broken (catalog.md, 2.3; user-guide.md, 1.3). Past the last step the word breaks.
 * Lays out like a smaller font and answers intrinsic measurements the same way.
 */
fun Modifier.shrinkToKeepWords(): Modifier =
    layout { measurable, constraints ->
        val longest = measurable.minIntrinsicWidth(Constraints.Infinity)
        val percent =
            if (!constraints.hasBoundedWidth) {
                TextSteps.first()
            } else {
                TextSteps.firstOrNull { longest * it / PERCENT <= constraints.maxWidth } ?: TextSteps.last()
            }
        val scale = percent / PERCENT

        fun unscaled(size: Int) = if (size == Constraints.Infinity) size else (size / scale).toInt()
        val placeable =
            measurable.measure(
                Constraints(
                    minWidth = unscaled(constraints.minWidth),
                    maxWidth = unscaled(constraints.maxWidth),
                    minHeight = unscaled(constraints.minHeight),
                    maxHeight = unscaled(constraints.maxHeight),
                ),
            )
        layout(ceil(placeable.width * scale).toInt(), ceil(placeable.height * scale).toInt()) {
            placeable.placeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
