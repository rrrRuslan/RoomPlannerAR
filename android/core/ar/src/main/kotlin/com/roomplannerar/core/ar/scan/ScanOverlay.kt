package com.roomplannerar.core.ar.scan

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Draws [drawing] with lines of the same width at any distance. */
@Composable
internal fun ScanOverlay(
    drawing: ScanDrawing,
    labels: ScanLabels,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        lines(drawing.walls, WALL_WIDTH)
        lines(drawing.openings, OPENING_WIDTH)
        lines(listOfNotNull(drawing.nextWall), WALL_WIDTH, dashes())
        drawing.otherCorners.forEach { dot(it) }
        drawing.firstCorner?.let {
            dot(it)
            // The snapped reticle has rings of its own there.
            if (!drawing.isClosing) ring(offset(it), FIRST_CORNER_RING)
        }
        drawing.lengths.forEach { length(it, labels, measurer) }
        drawing.reticle?.let { reticle(it) }
    }
}

private fun DrawScope.dashes() = PathEffect.dashPathEffect(floatArrayOf(DASH.toPx(), DASH.toPx()))

private fun DrawScope.reticle(reticle: ScreenReticle) =
    when (reticle) {
        ScreenReticle.Searching -> {
            ring(center, SEARCHING_RING, dashes())
        }

        is ScreenReticle.OnSurface -> {
            lines(reticle.rings.flatten(), RING_WIDTH)
            dot(reticle.center, RETICLE_DOT)
        }
    }

/** White with a dark edge: visible on any room. All edges go first, so that they do not cut the joined lines. */
private fun DrawScope.lines(
    lines: List<ScreenLine>,
    width: Dp,
    dashes: PathEffect? = null,
) = listOf(SCRIM to width + EDGE * 2, ON_IMAGE to width).forEach { (color, stroke) ->
    lines.forEach { drawLine(color, offset(it.from), offset(it.to), stroke.toPx(), StrokeCap.Round, dashes) }
}

private fun DrawScope.dot(
    point: ScreenPoint,
    size: Dp = CORNER_DOT,
) {
    drawCircle(SCRIM, (size / 2 + EDGE).toPx(), offset(point))
    drawCircle(ON_IMAGE, (size / 2).toPx(), offset(point))
}

private fun DrawScope.ring(
    center: Offset,
    size: Dp,
    dashes: PathEffect? = null,
) {
    drawCircle(SCRIM, (size / 2).toPx(), center, style = Stroke((RING_WIDTH + EDGE * 2).toPx(), pathEffect = dashes))
    drawCircle(ON_IMAGE, (size / 2).toPx(), center, style = Stroke(RING_WIDTH.toPx(), pathEffect = dashes))
}

private fun DrawScope.length(
    length: ScreenLength,
    labels: ScanLabels,
    measurer: TextMeasurer,
) {
    val text = measurer.measure(labels.format(length.meters), labels.textStyle, maxLines = 1)
    val padding = Offset(LABEL_PADDING.toPx(), LABEL_PADDING.toPx() / 2)
    val plate = Size(text.size.width + padding.x * 2, text.size.height + padding.y * 2)
    // Over the line and inside the screen.
    val middle = offset(length.at)
    val corner =
        Offset(
            (middle.x - plate.width / 2).coerceIn(0f, maxOf(0f, size.width - plate.width)),
            (middle.y - plate.height - LABEL_GAP.toPx()).coerceIn(0f, maxOf(0f, size.height - plate.height)),
        )
    drawRoundRect(labels.background, corner, plate, CornerRadius(LABEL_RADIUS.toPx()))
    drawText(text, topLeft = corner + padding)
}

private fun DrawScope.offset(point: ScreenPoint) =
    Offset(((point.x + 1) / 2 * size.width).toFloat(), ((1 - point.y) / 2 * size.height).toFloat())

// docs/design/screens/room-scan.md, 4.1; the tokens onImage and scrim are the same in both themes.
private val ON_IMAGE = Color(0xFFFFFFFF)
private val SCRIM = Color(0x80020203)
private val WALL_WIDTH = 3.dp
private val OPENING_WIDTH = 2.dp
private val RING_WIDTH = 2.dp
private val EDGE = 1.dp
private val DASH = 8.dp
private val CORNER_DOT = 12.dp
private val RETICLE_DOT = 4.dp
private val FIRST_CORNER_RING = 22.dp
private val SEARCHING_RING = 48.dp
private val LABEL_PADDING = 8.dp
private val LABEL_RADIUS = 8.dp
private val LABEL_GAP = 8.dp
