package com.roomplannerar.feature.consent

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.ui.banner.BannerKind
import com.roomplannerar.core.ui.banner.ConnectionBannerHost
import com.roomplannerar.core.ui.banner.LocalTopBannerInset
import com.roomplannerar.core.ui.banner.TopBannerInsetState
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
class PrivacyScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun privacy(
        name: String,
        state: PrivacyUiState,
        dark: Boolean = false,
        fontScale: Float = 1f,
        banner: BannerKind? = null,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        composeRule.setContent {
            RoomPlannerTheme(darkTheme = dark) {
                val insets = remember { TopBannerInsetState() }
                CompositionLocalProvider(LocalTopBannerInset provides insets) {
                    Box {
                        PrivacyScreen(state, {})
                        ConnectionBannerHost(kind = banner, insets = insets)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    @Test
    fun analytics_consentCanBeChangedLater_on() = privacy("privacy_on", PrivacyUiState(on = true))

    @Test
    fun analytics_consentCanBeChangedLater_onDark() = privacy("privacy_on_dark", PrivacyUiState(on = true), dark = true)

    @Test
    fun analytics_consentCanBeChangedLater_off() = privacy("privacy_off", PrivacyUiState(on = false))

    @Test
    fun analytics_consentCanBeChangedLater_offDark() =
        privacy("privacy_off_dark", PrivacyUiState(on = false), dark = true)

    @Test
    fun analytics_consentCanBeChangedLater_notSaved() =
        privacy("privacy_not_saved", PrivacyUiState(on = true, failure = PrivacyFailure.StillOn))

    @Test
    fun analytics_consentCanBeChangedLater_notSavedDark() =
        privacy("privacy_not_saved_dark", PrivacyUiState(on = false, failure = PrivacyFailure.StillOff), dark = true)

    @Test
    fun analytics_consentCanBeChangedLater_belowTheBanner() =
        privacy("privacy_banner", PrivacyUiState(on = true), banner = BannerKind.Lost)

    @Test
    @Config(qualifiers = SMALL)
    fun analytics_consentCanBeChangedLater_largestFont() =
        privacy("privacy_320_font", PrivacyUiState(on = true), fontScale = 2f)
}
