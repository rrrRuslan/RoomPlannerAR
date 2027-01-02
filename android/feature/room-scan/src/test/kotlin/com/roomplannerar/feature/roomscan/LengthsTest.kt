package com.roomplannerar.feature.roomscan

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.roomplannerar.core.ar.scan.LengthUnits
import com.roomplannerar.core.ar.scan.wallHeightLimits
import com.roomplannerar.core.ui.format.DeviceFormats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId
import java.util.Locale

/** `localization` for the lengths of a scan. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LengthsTest {
    private fun device(
        region: String,
        units: LengthUnits = LengthUnits.METRIC,
    ) = DeviceLengths(units, DeviceFormats(region, is24Hour = true, ZoneId.of("UTC")))

    private fun format(device: DeviceLengths) =
        LengthFormat(ApplicationProvider.getApplicationContext<Application>(), device)

    private val metric = format(device("UA"))
    private val imperial = format(device("US", LengthUnits.IMPERIAL))

    @Test
    fun localization_measurementDisplayFormats_metricValues() {
        assertEquals("3.46 m", metric.length(3.456))
        assertEquals("0.00 m", metric.length(0.0))
        assertEquals("0.90 × 2.10 m", metric.size(0.9, 2.1))
    }

    @Test
    fun localization_measurementDisplayFormats_imperialValues() {
        assertEquals("11 ft 4 in", imperial.length(3.456))
        // Not 12 ft 12 in, and no feet when there are none.
        assertEquals("13 ft 0 in", imperial.length(3.9605))
        assertEquals("8 in", imperial.length(0.2))
        assertEquals("0 in", imperial.length(0.0))
        assertEquals("2 ft 11 in × 6 ft 11 in", imperial.size(0.9, 2.1))
    }

    @Test
    fun localization_measurementDisplayFormats_invalidValue() {
        listOf(null, Double.NaN, Double.POSITIVE_INFINITY, -1.0).forEach { value ->
            assertEquals("—", metric.length(value))
            assertEquals("—", imperial.length(value))
        }
    }

    @Test
    fun localization_localeAwareNumberFormatting_decimalCommaRegion() {
        val german = format(device("DE"))

        assertEquals("3,46 m", german.length(3.456))
        assertEquals(
            "Enter a height from 1,50 to 6,00 m",
            german.heightRange(LengthUnits.METRIC.wallHeightLimits),
        )
        assertEquals("2,50", LengthInput.of(2.5, LengthUnits.METRIC, device("DE").formats).main)
        assertEquals("2.50", LengthInput.of(2.5, LengthUnits.METRIC, device("UA").formats).main)
    }

    @Test
    fun localization_measurementSystemFollowsTheDeviceRegion_regionsAndTheSetting() {
        val units =
            listOf("en-US", "my-MM", "en-LR", "uk-UA", "de-DE", "en-GB", "en", "es-419").associateWith {
                lengthUnits(Locale.forLanguageTag(it))
            }
        assertEquals(setOf("en-US", "my-MM", "en-LR"), units.filterValues { it == LengthUnits.IMPERIAL }.keys)
        assertEquals(LengthUnits.METRIC, lengthUnits(null))

        // "Regional preferences" of Android goes before the region.
        assertEquals(LengthUnits.METRIC, lengthUnits(Locale.forLanguageTag("en-US-u-ms-metric")))
        assertEquals(LengthUnits.METRIC, lengthUnits(Locale.forLanguageTag("en-US-u-ms-uksystem")))
        assertEquals(LengthUnits.IMPERIAL, lengthUnits(Locale.forLanguageTag("uk-UA-u-ms-ussystem")))
    }

    @Test
    fun roomScan_wallHeightInGuidedCapture_pointAndCommaInAnyRegion() {
        val field = LengthInput(LengthUnits.METRIC, "")
        val typed =
            mapOf("2.5" to 2.5, "2,5" to 2.5, " 2,50 m" to 2.5, "2" to 2.0, ",5" to 0.5, "3." to 3.0, "٢٫٥" to 2.5)
        typed.forEach { (text, meters) -> assertEquals(text, meters, field.withMain(text).meters()!!, 1e-9) }
        listOf("", ",", "abc", "-").forEach { assertNull(it, field.withMain(it).meters()) }
        // Only one separator and not without end.
        assertEquals("1.2345", field.withMain("1.2.3.4.5.6").main)
    }

    @Test
    fun roomScan_wallHeightInGuidedCapture_feetAndInches() {
        val field = LengthInput(LengthUnits.IMPERIAL, "")
        assertEquals(1.4986, field.withMain("4").withInches("11").meters()!!, 1e-9)
        assertEquals(
            LengthInput(LengthUnits.IMPERIAL, "4", "11"),
            LengthInput.of(1.4986, LengthUnits.IMPERIAL, device("US").formats),
        )
        assertNull(field.withMain("4").meters())
        assertNull(field.withInches("4").meters())
        assertNull(field.withMain("4").withInches("12").meters())
    }

    @Test
    fun roomScan_scanName_emojiCountsAsOneCharacter() {
        assertEquals(3, nameLength("ab\uD83D\uDE00"))
        // A family, a flag and a letter with a separate accent.
        assertEquals(1, nameLength("\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"))
        assertEquals(1, nameLength("\uD83C\uDDFA\uD83C\uDDE6"))
        assertEquals(1, nameLength("e\u0301"))
    }

    @Test
    fun roomScan_scanName_limitKeepsWholeCharacters() {
        val flag = "\uD83C\uDDFA\uD83C\uDDE6"
        assertEquals(flag.repeat(30), limitName(flag.repeat(40)))
        assertEquals("Living room", limitName("Living\nroom"))
        assertEquals("Kitchen", limitName("Kitchen"))
    }
}
