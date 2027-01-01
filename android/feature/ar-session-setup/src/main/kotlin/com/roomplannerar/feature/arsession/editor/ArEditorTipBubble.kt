package com.roomplannerar.feature.arsession.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.MinTouchTarget
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.feature.arsession.R

private val BubbleMaxWidth = 320.dp
private val BubbleElevation = 8.dp
private val ArrowWidth = 16.dp
private val ArrowHeight = 8.dp

/** The slots of the panel, from 0. */
private const val SECOND = 1
private const val MIDDLE = 2
private const val FOURTH = 3
private const val LAST = 4

/** From the left edge of a slot to its middle, in slots. */
private const val SLOT_MIDDLE = 0.5f

/** In two rows "Cancel" and "Save" are apart, and the three circles share the upper row. */
private const val CIRCLES = SLOTS - 2

/** In two rows "Save" is the right one of two buttons. */
private const val RIGHT_HALF = 0.75f

/**
 * A tip above the panel with an arrow to its button. It takes the height that is left: the text scrolls and the
 * button stays. The rest of the screen works.
 */
@Composable
fun ArEditorTipBubble(
    tip: EditorTip,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = AppTheme.extraColors.surfaceElevated
    // As wide as the panel, so that the arrows find its buttons.
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = Spacing.lg)) {
        val arrows = arrowsOf(tip, maxWidth, needsTwoRows(maxWidth))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = color,
                shadowElevation = BubbleElevation,
                modifier =
                    Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = Spacing.lg)
                        .widthIn(max = BubbleMaxWidth)
                        .fillMaxWidth(),
            ) {
                BubbleContent(tip, onNext)
            }
            Canvas(Modifier.fillMaxWidth().height(ArrowHeight)) {
                val half = ArrowWidth.toPx() / 2
                arrows.forEach { arrow ->
                    val x = arrow.toPx()
                    val triangle =
                        Path().apply {
                            moveTo(x - half, 0f)
                            lineTo(x + half, 0f)
                            lineTo(x, size.height)
                            close()
                        }
                    drawPath(triangle, color)
                }
            }
        }
    }
}

@Composable
private fun BubbleContent(
    tip: EditorTip,
    onNext: () -> Unit,
) {
    Column(Modifier.padding(Spacing.lg)) {
        val scroll = rememberScrollState()
        Box(Modifier.weight(1f, fill = false).verticalScroll(scroll)) {
            Text(
                stringResource(tip.text()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Surface(
            onClick = onNext,
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = AppTheme.extraColors.textAction,
            modifier =
                Modifier
                    .padding(top = Spacing.sm)
                    .fillMaxWidth()
                    .heightIn(min = MinTouchTarget)
                    .semantics { role = Role.Button },
        ) {
            Box(Modifier.padding(Spacing.sm), Alignment.Center) {
                val label = if (tip.isLast) R.string.ar_editor_tip_start else R.string.ar_editor_tip_next
                Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

/** Where the arrows are, from the left edge of the panel. */
private fun arrowsOf(
    tip: EditorTip,
    width: Dp,
    twoRows: Boolean,
): List<Dp> {
    val inner = width - PanelInsetHorizontal * 2

    fun slot(index: Int) =
        if (twoRows) {
            // The first circle is the second slot.
            PanelInsetHorizontal + inner / CIRCLES * (index - SLOT_MIDDLE)
        } else {
            PanelInsetHorizontal + inner / SLOTS * (index + SLOT_MIDDLE)
        }
    return when (tip.set) {
        EditorTipSet.BASICS -> {
            when (tip.step) {
                0 -> listOf(slot(MIDDLE))
                1 -> listOf(if (twoRows) width * RIGHT_HALF else slot(LAST))
                else -> listOf(slot(SECOND), slot(FOURTH))
            }
        }

        EditorTipSet.EDITING -> {
            listOf(slot(SECOND + tip.step))
        }
    }
}

@StringRes
private fun EditorTip.text(): Int {
    val basics = listOf(R.string.ar_editor_tip_add, R.string.ar_editor_tip_save, R.string.ar_editor_tip_media)
    val editing = listOf(R.string.ar_editor_tip_trash, R.string.ar_editor_tip_check, R.string.ar_editor_tip_swap)
    return if (set == EditorTipSet.BASICS) basics[step] else editing[step]
}
