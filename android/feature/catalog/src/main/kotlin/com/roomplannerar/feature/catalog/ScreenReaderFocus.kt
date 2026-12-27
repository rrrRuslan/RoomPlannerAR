package com.roomplannerar.feature.catalog

import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

private const val SCREEN_READER_SETTLE_MILLIS = 700L

/**
 * Moves the screen reader to [requester] (catalog.md, 8.2), as the gallery does after a deletion. Without touch
 * exploration nothing moves on the screen.
 */
@Composable
internal fun ScreenReaderFocus(
    requester: FocusRequester,
    key: Any?,
    enabled: Boolean = true,
) {
    val accessibility = LocalContext.current.getSystemService(AccessibilityManager::class.java)
    LaunchedEffect(key, enabled) {
        if (!enabled || !accessibility.isTouchExplorationEnabled) return@LaunchedEffect
        // The screen reader picks an element of its own first.
        delay(SCREEN_READER_SETTLE_MILLIS)
        withFrameNanos {}
        // The target may be scrolled out of the composition: then nothing happens.
        runCatching { requester.requestFocus() }
    }
}

/**
 * A clickable node takes no focus in touch mode, so a request for it would do nothing. The nodes the screen reader
 * returns to must be focusable there.
 */
internal fun Modifier.screenReaderTarget(requester: FocusRequester): Modifier =
    focusRequester(requester).focusProperties { canFocus = true }
