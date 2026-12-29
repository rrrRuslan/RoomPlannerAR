package com.roomplannerar.feature.onboarding

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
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
class OnboardingScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun intro(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) = capture(name, dark, fontScale, tips = false)

    private fun tips(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) = capture(name, dark, fontScale, tips = true)

    private fun capture(
        name: String,
        dark: Boolean,
        fontScale: Float,
        tips: Boolean,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        composeRule.setContent {
            RoomPlannerTheme(darkTheme = dark) { if (tips) TipsScreen({}) else IntroScreen({}) }
        }
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    @Test
    fun onboarding_firstLaunchIntroScreen_intro() = intro("intro")

    @Test
    fun onboarding_firstLaunchIntroScreen_introDark() = intro("intro_dark", dark = true)

    @Test
    @Config(qualifiers = SMALL)
    fun onboarding_oneTimeScreensSupportLargeText_intro() = intro("intro_320_font", fontScale = 2f)

    @Test
    fun onboarding_usageTipsConfirmationCompletesOnboarding_tips() = tips("tips")

    @Test
    fun onboarding_usageTipsConfirmationCompletesOnboarding_tipsDark() = tips("tips_dark", dark = true)

    @Test
    @Config(qualifiers = SMALL)
    fun onboarding_oneTimeScreensSupportLargeText_tips() = tips("tips_320_font", fontScale = 2f)
}
