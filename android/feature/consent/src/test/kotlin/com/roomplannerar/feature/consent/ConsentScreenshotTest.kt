package com.roomplannerar.feature.consent

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SMALL = "w320dp-h568dp-xhdpi"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7) // Espresso input injection breaks on SDK 36+
@OptIn(ExperimentalRoborazziApi::class)
class ConsentScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun consent(
        name: String,
        state: ConsentUiState = ConsentUiState(),
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        composeRule.setContent { RoomPlannerTheme(darkTheme = dark) { ConsentScreen(state, {}) } }
        val path = "src/test/snapshots/$name.png"
        if (state.saveFailed) {
            composeRule.waitForIdle()
            captureScreenRoboImage(path)
        } else {
            composeRule.onRoot().captureRoboImage(path)
        }
    }

    @Test
    fun analytics_consentBeforeDataCollection_request() = consent("consent")

    @Test
    fun analytics_consentBeforeDataCollection_requestDark() = consent("consent_dark", dark = true)

    @Test
    fun analytics_consentBeforeDataCollection_answerCannotBeStored() =
        consent("consent_save_failed", ConsentUiState(saveFailed = true))

    @Test
    fun analytics_consentBeforeDataCollection_answerCannotBeStoredDark() =
        consent("consent_save_failed_dark", ConsentUiState(saveFailed = true), dark = true)

    @Test
    @Config(qualifiers = SMALL)
    fun analytics_consentBeforeDataCollection_largestFontOnASmallScreen() =
        consent("consent_320_font", fontScale = 2f)

    @Test
    @Config(qualifiers = SMALL)
    fun analytics_consentBeforeDataCollection_answerCannotBeStoredWithTheLargestFont() =
        consent("consent_save_failed_320_font", ConsentUiState(saveFailed = true), fontScale = 2f)
}
