package com.roomplannerar.feature.gallery

import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private const val SCREEN_READER_SETTLE_MILLIS = 700L

/** Where the counter takes the focus from. */
internal val LocalCounterFocus = compositionLocalOf<FocusRequester?> { null }

/**
 * After a deletion the screen reader continues at the counter and reads what is left. With touch exploration on, the
 * list is first scrolled to it; without it nothing moves on the screen.
 */
@Composable
internal fun rememberCounterFocus(
    finished: Boolean,
    list: LazyListState,
    onAction: (GalleryAction) -> Unit,
): FocusRequester {
    val requester = remember { FocusRequester() }
    val accessibility = LocalContext.current.getSystemService(AccessibilityManager::class.java)
    val currentOnAction by rememberUpdatedState(onAction)
    val window = LocalWindowInfo.current
    LaunchedEffect(finished) {
        if (!finished) return@LaunchedEffect
        val screenReader = accessibility.isTouchExplorationEnabled
        if (screenReader) list.requestScrollToItem(0)
        // When the dialog goes away the screen reader picks an element of its own: the focus moves after that.
        snapshotFlow { window.isWindowFocused }.first { it }
        if (screenReader) delay(SCREEN_READER_SETTLE_MILLIS)
        withFrameNanos {}
        // A counter scrolled out of the list is not composed and cannot be focused.
        if (list.firstVisibleItemIndex == 0) requester.requestFocus()
        currentOnAction(DeletionAction.CounterFocused)
    }
    return requester
}
