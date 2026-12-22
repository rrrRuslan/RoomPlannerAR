package com.roomplannerar.nativeapp

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LocalizationTest {
    private val base: Context = ApplicationProvider.getApplicationContext()

    private fun string(
        locale: Locale,
        name: String,
    ): String {
        val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
        val ctx = base.createConfigurationContext(config)
        return ctx.getString(ctx.resources.getIdentifier(name, "string", base.packageName))
    }

    @Test
    fun localization_ExternalizedInterfaceStrings_bannerAndStateTextsComeFromResources() {
        val keys =
            listOf(
                "core_ui_banner_connection_lost",
                "core_ui_banner_connection_restored",
                "core_ui_offline_title",
                "core_ui_offline_message",
                "core_ui_error_title",
                "core_ui_retry",
            )
        keys.forEach { key ->
            val english = string(Locale.ENGLISH, key)
            val pseudo = string(Locale.forLanguageTag("en-XA"), key)
            // The accented pseudo-locale is generated from the same resource; a hard-coded string could not change.
            assertNotEquals("$key is not localizable", english, pseudo)
            assertTrue(pseudo.startsWith("["))
        }
    }

    @Test
    fun localization_FallbackToEnglishForUnsupportedLanguages_enGbUsesEnglish() {
        assertEquals(
            "Internet connection lost",
            string(Locale.forLanguageTag("en-GB"), "core_ui_banner_connection_lost"),
        )
    }

    @Test
    fun localization_FallbackToEnglishForUnsupportedLanguages_ukUaUsesEnglish() {
        assertEquals(
            "Internet connection lost",
            string(Locale.forLanguageTag("uk-UA"), "core_ui_banner_connection_lost"),
        )
    }

    @Test
    fun localization_FallbackToEnglishForUnsupportedLanguages_invalidTagUsesEnglish() {
        val invalid = Locale.forLanguageTag("!!-invalid") // parses to the undefined locale
        assertEquals("Internet connection lost", string(invalid, "core_ui_banner_connection_lost"))
    }

    @Test
    fun localization_FallbackToEnglishForUnsupportedLanguages_appLanguageListContainsOnlyEnglish() {
        val id = base.resources.getIdentifier("locales_config", "xml", base.packageName)
        val parser = base.resources.getXml(id)
        val locales = mutableListOf<String>()
        while (parser.next() != android.content.res.XmlResourceParser.END_DOCUMENT) {
            if (parser.eventType == android.content.res.XmlResourceParser.START_TAG && parser.name == "locale") {
                locales += parser.getAttributeValue("http://schemas.android.com/apk/res/android", "name")
            }
        }
        assertEquals(listOf("en"), locales)
    }
}
