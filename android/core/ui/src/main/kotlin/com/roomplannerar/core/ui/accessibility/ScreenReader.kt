package com.roomplannerar.core.ui.accessibility

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.focusable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

// Switch Access of Google and Universal switch of Samsung. Password managers use an accessibility service too,
// and must not change the player: the kind of feedback does not tell them apart.
private val SwitchServices = listOf("switchaccess", "universalswitch")

private fun AccessibilityManager.readerIsOn() =
    isEnabled &&
        (
            isTouchExplorationEnabled ||
                getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).orEmpty().any {
                    val id = it.id.orEmpty().lowercase()
                    SwitchServices.any(id::contains)
                }
        )

/** A screen reader or a switch is in use. */
@Composable
fun rememberScreenReaderOn(): Boolean {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager }
    var on by remember { mutableStateOf(manager.readerIsOn()) }
    DisposableEffect(manager) {
        val services = AccessibilityManager.AccessibilityStateChangeListener { on = manager.readerIsOn() }
        val exploration = AccessibilityManager.TouchExplorationStateChangeListener { on = manager.readerIsOn() }
        manager.addAccessibilityStateChangeListener(services)
        manager.addTouchExplorationStateChangeListener(exploration)
        on = manager.readerIsOn()
        onDispose {
            manager.removeAccessibilityStateChangeListener(services)
            manager.removeTouchExplorationStateChangeListener(exploration)
        }
    }
    return on
}

/** The screen reader puts its own focus on a new screen first; a request made before that is lost. */
private const val SCREEN_READER_SETTLE_MILLIS = 700L

/**
 * Takes the focus of the screen reader when the screen appears: for the title of a new step, which has the same
 * activity as the step before it. Nothing is focused without a screen reader or a switch.
 */
@Composable
fun Modifier.focusOnEntryForScreenReader(): Modifier {
    if (!rememberScreenReaderOn()) return this
    val requester = remember { FocusRequester() }
    LaunchedEffect(requester) {
        delay(SCREEN_READER_SETTLE_MILLIS)
        withFrameNanos {}
        requester.requestFocus()
    }
    // A text takes no focus in touch mode by itself.
    return focusRequester(requester).focusProperties { canFocus = true }.focusable()
}
