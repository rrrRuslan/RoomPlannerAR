package com.roomplannerar.core.ui.format

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DeviceFormatsTest {
    private val saved = Instant.parse("2026-12-12T15:05:00Z")

    private fun formats(
        region: String,
        is24Hour: Boolean = true,
        zone: String = "UTC",
    ) = DeviceFormats(region, is24Hour, ZoneId.of(zone))

    /** CLDR uses narrow and non-breaking spaces before AM/PM; the tests compare the words. */
    private fun DeviceFormats.savedAt() = dateTime(saved).replace(Regex("[\\u00A0\\u202F]"), " ")

    private fun DeviceFormats.numbers() = listOf(number(3.25), number(1234.5))

    @Test
    fun localization_LocaleAwareNumberFormatting_usRegion() {
        assertEquals(listOf("3.25", "1,234.5"), formats("US").numbers())
        assertEquals("12,345", formats("US").number(12_345L))
    }

    @Test
    fun localization_LocaleAwareNumberFormatting_regionWithItsOwnEnglishData() {
        assertEquals("en_DE", formattingLocale("DE").name)
        assertEquals(listOf("3,25", "1.234,5"), formats("DE").numbers())
    }

    @Test
    fun localization_LocaleAwareNumberFormatting_regionWithoutEnglishData() {
        assertEquals("en_001", formattingLocale("UA").name)
        assertEquals(listOf("3.25", "1,234.5"), formats("UA").numbers())
    }

    @Test
    fun localization_LocaleAwareNumberFormatting_unknownOrMissingRegion() {
        listOf("", "ZZ", "419").forEach { assertEquals(listOf("3.25", "1,234.5"), formats(it).numbers()) }
    }

    @Test
    fun localization_LocaleAwareDateAndTimeFormatting_usRegion() {
        assertEquals("Saturday, December 12, 2026 at 3:05 PM", formats("US", is24Hour = false).savedAt())
    }

    @Test
    fun localization_LocaleAwareDateAndTimeFormatting_userOverrides24HourSetting() {
        assertEquals("Saturday, December 12, 2026 at 15:05", formats("US").savedAt())
    }

    @Test
    fun localization_LocaleAwareDateAndTimeFormatting_deviceLocaleWithoutEnglishData() {
        assertEquals("Saturday, 12 December 2026 at 15:05", formats("UA").savedAt())
    }

    @Test
    fun localization_LocaleAwareDateAndTimeFormatting_deviceLocaleWithEnglishData() {
        assertEquals("Saturday, 12 December 2026 at 15:05", formats("DE").savedAt())
    }

    @Test
    fun localization_LocaleAwareDateAndTimeFormatting_twelveHourTimeInADayFirstRegion() {
        // CLDR en-001 writes "pm" in lower case; the spec example has "PM".
        assertEquals("Saturday, 12 December 2026 at 3:05 pm", formats("UA", is24Hour = false).savedAt())
    }

    @Test
    fun localization_LocaleAwareDateAndTimeFormatting_unknownRegion() {
        assertEquals(formats("UA").savedAt(), formats("ZZ").savedAt())
    }

    @Test
    fun localization_LocaleAwareDateAndTimeFormatting_timeZoneChangedAfterSaving() {
        assertEquals("Saturday, 12 December 2026 at 17:05", formats("UA", zone = "Europe/Kyiv").savedAt())
        assertEquals("Saturday, 12 December 2026 at 15:05", formats("UA", zone = "UTC").savedAt())
    }

    @Test
    @Config(qualifiers = "uk-rUA")
    fun localization_LocaleAwareDateAndTimeFormatting_regionAndHourSettingComeFromTheDevice() {
        val context: Context = ApplicationProvider.getApplicationContext()
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "12")
        assertEquals("UA", context.deviceFormats().region)
        assertEquals(false, context.deviceFormats().is24Hour)

        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "24")
        assertEquals(true, context.deviceFormats().is24Hour)
    }
}
