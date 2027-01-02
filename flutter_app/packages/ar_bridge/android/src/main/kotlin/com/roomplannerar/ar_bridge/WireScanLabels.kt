package com.roomplannerar.ar_bridge

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.roomplannerar.core.ar.scan.LengthUnits
import com.roomplannerar.core.ar.scan.ScanLabels
import kotlin.math.roundToLong

/** `ScanLabels` of `lib/src/guided_scan.dart`; until Dart sends one, the light theme of the app. */
internal data class WireScanLabels(
    val units: LengthUnits = LengthUnits.METRIC,
    val color: Long = 0xFF000000,
    val background: Long = 0xFFFFFFFF,
    val fontSize: Double = 13.0,
    val fontWeight: Int = 600,
    val lineHeight: Double = 1.38,
    val decimalSeparator: String = ".",
    val meters: String = "{value} m",
    val feetAndInches: String = "{feet} ft {inches} in",
    val inches: String = "{inches} in",
) {
    fun with(wire: Map<*, *>): WireScanLabels {
        fun number(key: String) = wire[key] as? Number

        fun text(key: String) = wire[key] as? String
        return copy(
            color = number("color")?.toLong() ?: color,
            background = number("background")?.toLong() ?: background,
            fontSize = number("fontSize")?.toDouble() ?: fontSize,
            fontWeight = number("fontWeight")?.toInt() ?: fontWeight,
            lineHeight = number("lineHeight")?.toDouble() ?: lineHeight,
            decimalSeparator = text("decimalSeparator") ?: decimalSeparator,
            meters = text("meters") ?: meters,
            feetAndInches = text("feetAndInches") ?: feetAndInches,
            inches = text("inches") ?: inches,
        )
    }

    fun toLabels() =
        ScanLabels(
            format = ::format,
            textStyle =
                TextStyle(
                    color = Color(color),
                    fontSize = fontSize.sp,
                    fontWeight = FontWeight(fontWeight),
                    lineHeight = (fontSize * lineHeight).sp,
                ),
            background = Color(background),
        )

    /** `localization`, "Measurement display formats". */
    fun format(length: Double): String {
        if (units == LengthUnits.METRIC) {
            val centimeters = (length * 100).roundToLong()
            val digits = (centimeters % 100).toString().padStart(2, '0')
            return meters.replace("{value}", "${centimeters / 100}$decimalSeparator$digits")
        }
        val total = (length / INCH).roundToLong()
        val pattern = if (total < INCHES_IN_FOOT) inches else feetAndInches
        return pattern
            .replace("{feet}", "${total / INCHES_IN_FOOT}")
            .replace("{inches}", "${total % INCHES_IN_FOOT}")
    }

    private companion object {
        const val INCH = 0.0254
        const val INCHES_IN_FOOT = 12
    }
}
