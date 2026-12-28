package com.roomplannerar.feature.guide

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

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
internal fun rememberScreenReaderOn(): Boolean {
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
