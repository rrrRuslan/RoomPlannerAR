package com.roomplannerar.core.ar.view

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import com.roomplannerar.core.ar.placement.ItemGestures
import com.roomplannerar.core.ar.placement.ViewPoint
import kotlin.math.abs

/**
 * One finger moves an item, two fingers turn it, a long press selects it. Touches that do not start on an item are
 * not consumed and go on to the parents.
 */
internal fun Modifier.itemGestures(gestures: ItemGestures): Modifier =
    pointerInput(gestures) {
        awaitEachGesture {
            val down = awaitFirstDown()
            var first: PointerEvent? = null
            val isLongPress =
                withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    do {
                        val event = awaitPointerEvent()
                        first = event
                    } while (isStill(down, event))
                } == null
            val event = first
            when {
                isLongPress -> if (gestures.onLongPress(point(down.position))) consumeUntilUp()
                event != null && event.pressed().size > 1 -> turn(gestures, event)
                event != null && event.pressed().size == 1 -> move(gestures, down, event)
            }
        }
    }

private suspend fun AwaitPointerEventScope.move(
    gestures: ItemGestures,
    down: PointerInputChange,
    first: PointerEvent,
) {
    if (!gestures.onMoveStart(down = point(down.position), at = point(first.pressed().first().position))) return
    var event = first
    try {
        while (event.pressed().size == 1) {
            gestures.onMove(point(event.pressed().first().position))
            event.changes.forEach { it.consume() }
            event = awaitPointerEvent()
        }
    } finally {
        gestures.onMoveEnd()
    }
    if (event.pressed().size > 1) turn(gestures, event)
}

private suspend fun AwaitPointerEventScope.turn(
    gestures: ItemGestures,
    first: PointerEvent,
) {
    if (!gestures.onTurnStart(first.pressed().map { point(it.position) })) return
    var event = first
    // Two fingers never lie quite still: a pinch must not turn the item, so a turn starts past the touch slop.
    var beforeTurn = 0f
    var isTurning = false
    try {
        while (event.pressed().size > 1) {
            val rotation = event.calculateRotation()
            if (isTurning) {
                gestures.onTurn(rotation.toDouble())
            } else {
                beforeTurn += rotation
                val way = Math.toRadians(abs(beforeTurn).toDouble()) * event.calculateCentroidSize(useCurrent = false)
                isTurning = way > viewConfiguration.touchSlop
            }
            event.changes.forEach { it.consume() }
            event = awaitPointerEvent()
        }
    } finally {
        gestures.onTurnEnd()
    }
    // One of the two fingers is up: the other one does not move the item.
    consumeUntilUp()
}

/** The only finger is down and has not moved away. */
private fun AwaitPointerEventScope.isStill(
    down: PointerInputChange,
    event: PointerEvent,
): Boolean {
    val position = event.pressed().singleOrNull()?.position ?: return false
    return (position - down.position).getDistance() <= viewConfiguration.touchSlop
}

private suspend fun AwaitPointerEventScope.consumeUntilUp() {
    while (currentEvent.pressed().isNotEmpty()) {
        awaitPointerEvent().changes.forEach { it.consume() }
    }
}

private fun PointerEvent.pressed() = changes.filter { it.pressed }

private fun AwaitPointerEventScope.point(position: Offset) =
    ViewPoint(x = 2.0 * position.x / size.width - 1, y = 1 - 2.0 * position.y / size.height)
