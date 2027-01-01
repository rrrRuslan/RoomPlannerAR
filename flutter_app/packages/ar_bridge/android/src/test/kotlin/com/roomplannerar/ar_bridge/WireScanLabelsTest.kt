package com.roomplannerar.ar_bridge

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.roomplannerar.core.ar.scan.LengthUnits
import org.junit.Assert.assertEquals
import org.junit.Test

/** The examples are those of `localization`, "Measurement display formats". */
class WireScanLabelsTest {
    private val metric = WireScanLabels()
    private val imperial = WireScanLabels(LengthUnits.IMPERIAL)

    @Test
    fun localization_measurementDisplayFormats_metricValues() {
        assertEquals("3.46 m", metric.format(3.456))
        assertEquals("4.05 m", metric.format(4.0501))
        assertEquals("3,46 m", metric.with(mapOf("decimalSeparator" to ",")).format(3.456))
    }

    @Test
    fun localization_measurementDisplayFormats_imperialValues() {
        assertEquals("11 ft 4 in", imperial.format(3.456))
        assertEquals("13 ft 0 in", imperial.format(3.9605))
        assertEquals("8 in", imperial.format(0.2))
    }

    @Test
    fun localization_measurementDisplayFormats_textsOfTheApp() {
        val texts = mapOf("meters" to "{value} M", "feetAndInches" to "{feet}' {inches}\"", "inches" to "{inches}\"")
        assertEquals("3.46 M", metric.with(texts).format(3.456))
        assertEquals("11' 4\"", imperial.with(texts).format(3.456))
        assertEquals("8\"", imperial.with(texts).format(0.2))
    }

    @Test
    fun roomScan_guidedCornerCapture_labelsOfTheTheme() {
        // The codec gives a color as Long or Int, whatever it fits into.
        val wire =
            mapOf(
                "color" to 0xFF102030,
                "background" to 0x10203040,
                "fontSize" to 20.0,
                "fontWeight" to 700,
                "lineHeight" to 1.5,
            )
        val labels = metric.with(wire).toLabels()

        assertEquals(Color(0xFF102030), labels.textStyle.color)
        assertEquals(Color(0x10203040), labels.background)
        assertEquals(20.sp, labels.textStyle.fontSize)
        assertEquals(30.sp, labels.textStyle.lineHeight)
        assertEquals(FontWeight.Bold, labels.textStyle.fontWeight)
    }
}
