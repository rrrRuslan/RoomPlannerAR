package com.roomplannerar.core.ui.format

import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.LocaleList
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RememberDeviceFormatsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val defaultZone = TimeZone.getDefault()

    @After
    fun restoreZone() = TimeZone.setDefault(defaultZone)

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun hourSetting(value: String) =
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, value)

    private var systemLocales = LocaleList.forLanguageTags("en-US")

    private fun showSettings() {
        // The system locale can change under a running screen, without recreating the activity.
        val localeManager =
            mockk<LocaleManager> {
                every { systemLocales } answers
                    { this@RememberDeviceFormatsTest.systemLocales }
            }
        val device =
            object : ContextWrapper(context) {
                override fun getSystemService(name: String): Any? =
                    if (name == LOCALE_SERVICE) localeManager else super.getSystemService(name)
            }
        composeRule.setContent {
            CompositionLocalProvider(LocalContext provides device) {
                val formats = rememberDeviceFormats()
                Text("${formats.region} ${formats.is24Hour} ${formats.number(1234.5)}")
                Text(formats.zone.id)
            }
        }
    }

    private fun send(action: String) {
        context.sendBroadcast(Intent(action))
        composeRule.waitForIdle()
    }

    @Test
    fun localization_LocaleAwareDateAndTimeFormatting_hourSettingChangedWhileRunning() {
        hourSetting("12")
        showSettings()
        composeRule.onNodeWithText("US false 1,234.5").assertExists()

        hourSetting("24")
        send(Intent.ACTION_TIME_CHANGED)

        composeRule.onNodeWithText("US true 1,234.5").assertExists()
    }

    @Test
    fun localization_LocaleAwareNumberFormatting_regionChangedWhileRunning() {
        hourSetting("24")
        showSettings()
        composeRule.onNodeWithText("US true 1,234.5").assertExists()

        systemLocales = LocaleList.forLanguageTags("de-DE")
        send(Intent.ACTION_LOCALE_CHANGED)

        composeRule.onNodeWithText("DE true 1.234,5").assertExists()
    }

    @Test
    fun localization_LocaleAwareDateAndTimeFormatting_timeZoneChangedWhileRunning() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        showSettings()
        composeRule.onNodeWithText("UTC").assertExists()

        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Kyiv"))
        send(Intent.ACTION_TIMEZONE_CHANGED)

        composeRule.onNodeWithText("Europe/Kyiv").assertExists()
    }

    @Test
    fun localization_LocaleAwareDateAndTimeFormatting_settingsReadAgainOnResume() {
        hourSetting("12")
        showSettings()
        composeRule.onNodeWithText("US false 1,234.5").assertExists()

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        hourSetting("24") // no broadcast
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("US true 1,234.5").assertExists()
    }
}
