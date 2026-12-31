package com.roomplannerar.core.ui.onetime

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay

/** The second tap of a double tap comes within this time; longer than the fade between two screens. */
private const val SETTLE_MILLIS = 300L

/**
 * A screen that replaces another one takes no touches until it has been there for a moment and [moving] is over: the
 * buttons of the two are often in the same place, and the second tap of a double tap would answer a screen the user
 * has not seen. Only touches are dropped: a screen reader presses through semantics, and nothing looks disabled.
 */
@Composable
fun SettledTouches(
    moving: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SETTLE_MILLIS)
        settled = true
    }
    val block =
        if (settled && !moving) {
            Modifier
        } else {
            Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            }
        }
    Box(modifier.then(block), propagateMinConstraints = true) { content() }
}
