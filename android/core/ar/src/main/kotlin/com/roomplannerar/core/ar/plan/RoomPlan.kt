package com.roomplannerar.core.ar.plan

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.ar.model.FloorPoint
import com.roomplannerar.core.ar.model.RoomModel
import com.roomplannerar.core.ar.scan.FloorSegment
import kotlin.math.PI
import kotlin.math.atan2

/** The colours of a plan; the theme belongs to the screen. */
data class RoomPlanStyle(
    val wall: Color,
    val objectFill: Color,
    val objectBorder: Color,
    /** With the colour of the text. */
    val length: TextStyle,
)

/**
 * The room from above, the whole of it in the middle of the place: walls with their lengths, doors with an arc,
 * windows with a double line, passages as gaps, objects as rectangles. No touches and no semantics.
 */
@Composable
fun RoomPlan(
    model: RoomModel,
    style: RoomPlanStyle,
    formatLength: (meters: Double) -> String,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier) { drawRoomPlan(model, style, PlanLengths(measurer, formatLength)) }
}

/** How to write the lengths of the walls. */
class PlanLengths(
    val measurer: TextMeasurer,
    val format: (meters: Double) -> String,
)

/** The same in any canvas, such as a small picture of the scan; without [lengths] it has no text. */
fun DrawScope.drawRoomPlan(
    model: RoomModel,
    style: RoomPlanStyle,
    lengths: PlanLengths?,
) {
    val plan = RoomPlanGeometry(model)
    val texts =
        lengths?.let {
            plan.walls.map { wall ->
                it.measurer.measure(it.format(wall.line.length), style.length)
            }
        }
    val textSpace = texts?.maxOfOrNull { it.size.height + LENGTH_GAP.toPx() } ?: 0f
    val scale = PlanScale(plan.points, Rect(Offset.Zero, size).deflate(WALL.toPx() + textSpace))

    plan.objects.forEach { corners ->
        val path = Path()
        path.addPoly(corners.map(scale::toScreen))
        drawPath(path, style.objectFill)
        drawPath(path, style.objectBorder, style = Stroke(THIN.toPx()))
    }
    plan.solidWalls.forEach { wall ->
        drawLine(style.wall, scale.toScreen(wall.start), scale.toScreen(wall.end), WALL.toPx(), StrokeCap.Round)
    }
    plan.windows.forEach { window(it, scale, style.wall) }
    plan.doors.forEach { door(it, scale, style.wall) }
    texts?.let { lengths(plan.walls, it, scale) }
}

/** Meters to pixels: X to the right and Z down, otherwise the plan is mirrored. */
private class PlanScale(
    points: List<FloorPoint>,
    place: Rect,
) {
    private val left = points.minOf { it.x }
    private val top = points.minOf { it.z }
    private val width = points.maxOf { it.x } - left
    private val height = points.maxOf { it.z } - top
    private val center = place.center

    // A single wall has no width or no height.
    private val pixelsPerMeter =
        minOf(
            if (width > 0) place.width / width else Double.MAX_VALUE,
            if (height > 0) place.height / height else Double.MAX_VALUE,
        ).coerceAtLeast(0.0)

    fun toScreen(point: FloorPoint) =
        Offset(
            (center.x + (point.x - left - width / 2) * pixelsPerMeter).toFloat(),
            (center.y + (point.z - top - height / 2) * pixelsPerMeter).toFloat(),
        )
}

private fun Path.addPoly(points: List<Offset>) {
    moveTo(points.first().x, points.first().y)
    points.drop(1).forEach { lineTo(it.x, it.y) }
    close()
}

private fun DrawScope.window(
    window: FloorSegment,
    scale: PlanScale,
    color: Color,
) {
    val start = scale.toScreen(window.start)
    val end = scale.toScreen(window.end)
    val along = (end - start) / (end - start).getDistance()
    val side = Offset(-along.y, along.x) * (WINDOW_GAP.toPx() / 2)
    listOf(side, -side).forEach { drawLine(color, start + it, end + it, THIN.toPx()) }
}

/** The open leaf and the way of its edge, inside the room. */
private fun DrawScope.door(
    door: PlanWall,
    scale: PlanScale,
    color: Color,
) {
    val hinge = scale.toScreen(door.line.start)
    val closed = scale.toScreen(door.line.end)
    val width = (closed - hinge).getDistance()
    val inward = Offset(door.inward.x.toFloat(), door.inward.z.toFloat())
    drawLine(color, hinge, hinge + inward * width, THIN.toPx())
    val from = degrees(closed - hinge)
    val isClockwise = (closed - hinge).run { x * inward.y - y * inward.x } > 0
    drawArc(
        color = color,
        startAngle = from,
        sweepAngle = if (isClockwise) QUARTER else -QUARTER,
        useCenter = false,
        topLeft = hinge - Offset(width, width),
        size = Size(2 * width, 2 * width),
        style = Stroke(THIN.toPx()),
    )
}

/** Along the walls on the outside. A text that would lie on one of a longer wall is left out. */
private fun DrawScope.lengths(
    walls: List<PlanWall>,
    texts: List<TextLayoutResult>,
    scale: PlanScale,
) {
    val drawn = mutableListOf<TextPlace>()
    walls.zip(texts).sortedByDescending { it.first.line.length }.forEach { (wall, text) ->
        val start = scale.toScreen(wall.line.start)
        val end = scale.toScreen(wall.line.end)
        val outward = Offset(-wall.inward.x.toFloat(), -wall.inward.z.toFloat())
        val place =
            TextPlace(
                center = (start + end) / 2f + outward * (LENGTH_GAP.toPx() + text.size.height / 2f),
                angle = upright(degrees(end - start)),
                width = text.size.width.toFloat(),
                height = text.size.height.toFloat(),
            )
        if (drawn.none(place::overlaps)) {
            drawn += place
            rotate(place.angle, place.center) {
                drawText(text, topLeft = place.center - Offset(place.width / 2, place.height / 2))
            }
        }
    }
}

/** Never upside down; on a vertical wall, also on one that is not quite so, from the bottom to the top. */
private fun upright(degrees: Float) =
    when {
        degrees > QUARTER - VERTICAL -> degrees - HALF
        degrees <= -QUARTER - VERTICAL -> degrees + HALF
        else -> degrees
    }

private fun degrees(direction: Offset) = atan2(direction.y, direction.x) * HALF / PI.toFloat()

private val WALL = 3.dp
private val THIN = 1.5.dp
private val WINDOW_GAP = 4.dp
private val LENGTH_GAP = 6.dp
private const val QUARTER = 90f
private const val HALF = 180f
private const val VERTICAL = 1f
