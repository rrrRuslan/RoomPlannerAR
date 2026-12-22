package com.roomplannerar.core.ui.banner

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7) // Espresso input injection breaks on SDK 36+
class ConnectionBannerTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Composable
    private fun Frame(
        dark: Boolean,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        val density = LocalDensity.current
        RoomPlannerTheme(darkTheme = dark) {
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                Box(
                    Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background),
                ) { content() }
            }
        }
    }

    private fun snapshot(
        name: String,
        kind: BannerKind,
        dark: Boolean = false,
        fontScale: Float = 1f,
        safeTop: Int = 24,
        inset: Int = 0,
        overMedia: Boolean = false,
    ) {
        composeRule.mainClock.autoAdvance = false
        val insets =
            TopBannerInsetState().apply {
                this.inset = inset.dp
                this.overMedia = overMedia
            }
        composeRule.setContent {
            Frame(dark, fontScale) {
                ConnectionBannerHost(kind = kind, insets = insets, safeTop = safeTop.dp, reduceMotion = true)
            }
        }
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    @Test
    fun connectivity_ConnectionLostBanner_lightSnapshot() = snapshot("banner_lost_light", BannerKind.Lost)

    @Test
    fun connectivity_ConnectionLostBanner_darkSnapshot() = snapshot("banner_lost_dark", BannerKind.Lost, dark = true)

    @Test
    fun connectivity_ConnectionRestoredBanner_lightSnapshot() = snapshot("banner_restored_light", BannerKind.Restored)

    @Test
    fun connectivity_ConnectionRestoredBanner_darkSnapshot() =
        snapshot(
            "banner_restored_dark",
            BannerKind.Restored,
            dark = true,
        )

    @Test
    fun connectivity_ConnectionBannersAreAccessible_largeSystemFontShowsFullText() =
        snapshot("banner_restored_font200", BannerKind.Restored, fontScale = 2f)

    @Test
    fun connectivity_ConnectionBannersAreAccessible_largeSystemFontLostDark() =
        snapshot("banner_lost_font200_dark", BannerKind.Lost, dark = true, fontScale = 2f)

    @Test
    fun connectivity_ConnectionBannersAreAccessible_displayCutoutPushesBannerDown() =
        snapshot("banner_lost_cutout", BannerKind.Lost, safeTop = 48)

    @Test
    fun connectivity_ConnectionLostBanner_fullScreenScreenBannerSitsBelowTopControls() =
        snapshot("banner_lost_over_media_below_controls", BannerKind.Lost, inset = 64, overMedia = true)

    @Test
    fun connectivity_ConnectionBannersAreAccessible_largeFontWithCutoutRestored() =
        snapshot("banner_restored_font200_cutout", BannerKind.Restored, fontScale = 2f, safeTop = 48, inset = 56)

    @Test
    fun connectivity_ConnectionBannersAreAccessible_announcedAsLiveRegionWithoutFocus() {
        composeRule.setContent { RoomPlannerTheme { ConnectionBanner(BannerKind.Lost) } }
        val banner = composeRule.onNode(hasText("Internet connection lost"), useUnmergedTree = false)
        banner.assert(
            androidx.compose.ui.test.SemanticsMatcher.expectValue(
                SemanticsProperties.LiveRegion,
                androidx.compose.ui.semantics.LiveRegionMode.Polite,
            ),
        )
        banner.assertHasNoClickAction()
        composeRule.onAllNodes(isFocusable()).assertCountEquals(0)
    }

    @Test
    fun connectivity_ConnectionLostBanner_atMostOneBannerAndPersistsAcrossNavigation() {
        var kind by mutableStateOf<BannerKind?>(BannerKind.Lost)
        var screen by mutableStateOf("catalog")
        composeRule.setContent {
            val insets = remember { TopBannerInsetState() }
            RoomPlannerTheme {
                Box(Modifier.fillMaxSize()) {
                    androidx.compose.material3.Text(screen) // stands for the navigated screen under the banner
                    ConnectionBannerHost(kind = kind, insets = insets, safeTop = 0.dp, reduceMotion = true)
                }
            }
        }
        composeRule.onNodeWithText("Internet connection lost").assertExists()
        screen = "details" // navigation happens below the overlay
        composeRule.waitForIdle()
        composeRule.onNodeWithText("details").assertExists()
        composeRule.onAllNodesWithText("Internet connection lost").assertCountEquals(1)
        kind = BannerKind.Restored // Restored replaces Lost: still one banner
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onAllNodesWithText("Internet connection lost").assertCountEquals(0)
        composeRule.onAllNodesWithText("Internet connection restored").assertCountEquals(1)
    }

    @Test
    fun connectivity_ConnectionLostBanner_publishedInsetMovesBannerBelowControlsAndResets() {
        val insets = TopBannerInsetState()
        var shown by mutableStateOf(true)
        composeRule.setContent {
            CompositionLocalProvider(LocalTopBannerInset provides insets) {
                if (shown) PublishTopBannerInset(inset = 64.dp, overMedia = true)
            }
        }
        assertEquals(64.dp, insets.inset)
        assertEquals(true, insets.overMedia)
        shown = false
        composeRule.waitForIdle()
        assertEquals(0.dp, insets.inset)
        assertEquals(false, insets.overMedia)
    }

    @Test
    fun connectivity_ConnectionLostBanner_bannerDoesNotInterceptTouchesOfScreenBelow() {
        var clicks = 0
        composeRule.setContent {
            val insets = remember { TopBannerInsetState() }
            RoomPlannerTheme {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.White)
                            .then(Modifier.clickableForTest { clicks++ }),
                    )
                    ConnectionBannerHost(kind = BannerKind.Lost, insets = insets, safeTop = 0.dp, reduceMotion = true)
                }
            }
        }
        // The click lands on the banner's area (top-centre); the screen below still receives it.
        composeRule.onNodeWithText("Internet connection lost").performTouchInputClick()
        assertEquals(1, clicks)
    }

    @Test
    fun connectivity_ConnectionLostBanner_oldScreenLeavingDoesNotEraseInsetOfNewScreen() {
        val insets = TopBannerInsetState()
        var oldShown by mutableStateOf(true)
        var newShown by mutableStateOf(false)
        composeRule.setContent {
            CompositionLocalProvider(LocalTopBannerInset provides insets) {
                if (oldShown) PublishTopBannerInset(inset = 56.dp)
                if (newShown) PublishTopBannerInset(inset = 64.dp, overMedia = true)
            }
        }
        assertEquals(56.dp, insets.inset)
        newShown = true // transition: both screens are composed
        composeRule.waitForIdle()
        assertEquals(64.dp, insets.inset)
        assertEquals(true, insets.overMedia)
        oldShown = false // the old screen leaves after the new one entered
        composeRule.waitForIdle()
        assertEquals(64.dp, insets.inset)
        assertEquals(true, insets.overMedia)
        newShown = false
        composeRule.waitForIdle()
        assertEquals(0.dp, insets.inset)
        assertEquals(false, insets.overMedia)
    }
}
