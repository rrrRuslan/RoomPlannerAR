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

private const val READERS =
    AccessibilityServiceInfo.FEEDBACK_SPOKEN or
        AccessibilityServiceInfo.FEEDBACK_GENERIC or // Switch Access
        AccessibilityServiceInfo.FEEDBACK_BRAILLE

private fun AccessibilityManager.readerIsOn() =
    isEnabled && getEnabledAccessibilityServiceList(READERS).orEmpty().isNotEmpty()

/** A screen reader or a switch is in use. */
@Composable
internal fun rememberScreenReaderOn(): Boolean {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager }
    var on by remember { mutableStateOf(manager.readerIsOn()) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.AccessibilityStateChangeListener { on = manager.readerIsOn() }
        manager.addAccessibilityStateChangeListener(listener)
        on = manager.readerIsOn()
        onDispose { manager.removeAccessibilityStateChangeListener(listener) }
    }
    return on
}
