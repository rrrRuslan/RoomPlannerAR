package com.roomplannerar.core.ui.format

import android.app.Application
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.icu.util.ULocale
import android.os.LocaleList
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

// Android 10, the minimum of the app, and the newest version Robolectric offers.
private const val OLDEST_SDK = 29
private const val NEWEST_SDK = 37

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
        assertEquals("Saturday, 12 December 2026 at 3:05 pm", formats("UA", is24Hour = false).savedAt())
    }

    /** Newer Android has `en-UA` of its own; the frozen list of CLDR 42 does not. */
    @Test
    @Config(sdk = [NEWEST_SDK])
    fun localization_LocaleAwareNumberFormatting_regionKnownOnlyToTheSystem() {
        assertTrue(ULocale.getAvailableLocales().any { it.name == "en_UA" })

        assertEquals("en_001", formattingLocale("UA").name)
        assertEquals(listOf("3.25", "1,234.5"), formats("UA").numbers())
        assertEquals("Saturday, 12 December 2026 at 3:05 pm", formats("UA", is24Hour = false).savedAt())
    }

    /** Where the ICU of Android 10 or of the newest version differs from CLDR 42 in what the user sees. */
    @Test
    @Config(sdk = [OLDEST_SDK, NEWEST_SDK])
    fun localization_LocaleAwareDateAndTimeFormatting_sameLookOnEveryAndroidVersion() {
        val numbers = listOf("150", "CH", "IN").map { formats(it).number(1_234_567.891).replace('\u00A0', ' ') }
        assertEquals(listOf("1,234,567.891", "1\u2019234\u2019567.891", "12,34,567.891"), numbers)
        assertEquals(106, englishRegions.size)

        val twelveHour = listOf("AE", "IE", "IN", "MV", "PH").map { formats(it, is24Hour = false).savedAt() }
        assertEquals(
            listOf(
                "Saturday, 12 December 2026 at 3:05 PM",
                "Saturday 12 December 2026 at 3:05 p.m.",
                "Saturday, 12 December, 2026 at 3:05 pm",
                "Saturday 12 December 2026 at 3:05 pm",
                "Saturday, December 12, 2026 at 3:05 PM",
            ),
            twelveHour,
        )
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

    @Test
    fun localization_LocaleAwareDateAndTimeFormatting_hourSettingAppliesInEveryEnglishRegion() {
        val wrong =
            englishRegions.flatMap { region ->
                listOf(true, false).mapNotNull { is24Hour ->
                    val symbols = formats(region, is24Hour).dateTimePattern().replace(Regex("'[^']*'"), "")
                    val expected = if (is24Hour) "Hk" else "hK"
                    val other = if (is24Hour) "hKabB" else "Hk"
                    val ok = symbols.any { it in expected } && symbols.none { it in other } && 'y' in symbols
                    "$region $is24Hour $symbols".takeUnless { ok }
                }
            }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test
    fun localization_LocaleAwareDateAndTimeFormatting_appLanguageDoesNotChangeTheDefaultHourFormat() {
        val app: Context = ApplicationProvider.getApplicationContext()
        val english =
            app.createConfigurationContext(
                Configuration(app.resources.configuration).apply { setLocale(Locale.ENGLISH) },
            )
        val localeManager =
            mockk<LocaleManager> { every { systemLocales } returns LocaleList.forLanguageTags("de-DE") }
        val context =
            object : ContextWrapper(english) {
                override fun getSystemService(name: String): Any? =
                    if (name == LOCALE_SERVICE) localeManager else super.getSystemService(name)
            }
        // No 12/24-hour choice in the settings; the app language alone would mean 12-hour time.
        assertEquals(
            false,
            android.text.format.DateFormat
                .is24HourFormat(context),
        )

        assertEquals(true, context.deviceFormats().is24Hour)
    }
}
