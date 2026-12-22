package com.roomplannerar.core.ui.banner

import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput

internal fun Modifier.clickableForTest(onClick: () -> Unit): Modifier = clickable(onClick = onClick)

internal fun SemanticsNodeInteraction.performTouchInputClick() = performTouchInput { click(center) }
