package com.roomplannerar.core.ar.scan

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

/** How the lengths of the walls look: the region and the theme belong to the screen. */
class ScanLabels(
    val format: (meters: Double) -> String,
    val textStyle: TextStyle,
    val background: Color,
)
