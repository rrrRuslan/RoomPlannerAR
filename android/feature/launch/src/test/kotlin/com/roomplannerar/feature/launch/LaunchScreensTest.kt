package com.roomplannerar.feature.launch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.ui.banner.BannerKind
import com.roomplannerar.core.ui.banner.ConnectionBannerHost
import com.roomplannerar.core.ui.banner.LocalTopBannerInset
import com.roomplannerar.core.ui.banner.TopBannerInsetState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** One snapshot per state, light and dark, plus the largest system font. Record: `./gradlew recordRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7) // Espresso input injection breaks on SDK 36+
class LaunchScreensTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun snapshot(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        composeRule.mainClock.autoAdvance = false // freeze spinners and animations
        composeRule.setContent { Themed(dark, fontScale, content) }
        composeRule.mainClock.advanceTimeBy(SNAPSHOT_SETTLE_MILLIS)
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    @Composable
    private fun Themed(
        dark: Boolean,
        fontScale: Float,
        content: @Composable () -> Unit,
    ) {
        val density = LocalDensity.current
        RoomPlannerTheme(darkTheme = dark) {
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
            }
        }
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_laterIsReadableInBothThemes() {
        val ratios = mutableListOf<Float>()
        composeRule.setContent {
            listOf(false, true).forEach { dark ->
                RoomPlannerTheme(darkTheme = dark) {
                    val text = AppTheme.extraColors.textAction.luminance()
                    val surface = AppTheme.extraColors.surfaceElevated.luminance()
                    ratios += (maxOf(text, surface) + CONTRAST_OFFSET) / (minOf(text, surface) + CONTRAST_OFFSET)
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(2, ratios.size)
        ratios.forEach { assertTrue("contrast $it", it >= MIN_TEXT_CONTRAST) }
    }

    // --- Splash ---

    @Test
    fun appLaunch_brandedSplashOnColdStart_staticLastFrameForReduceMotion() =
        snapshot("launch_splash_reduce_motion") { SplashScreen(true, {}, reduceMotion = true) }

    @Test
    fun appLaunch_brandedSplashOnColdStart_staticFallbackWhenTheAnimationCannotBePlayed() =
        snapshot("launch_splash_fallback") { SplashScreen(false, {}, animationAvailable = false) }

    @Test
    fun appLaunch_brandedSplashOnColdStart_firstLaunchSplashHasNoTapAction() {
        var finished: Boolean? = null
        composeRule.setContent { SplashScreen(true, { finished = it }, reduceMotion = true) }
        composeRule.onNodeWithTag(SPLASH_TAG).assert(
            androidx.compose.ui.test.SemanticsMatcher("no click action") {
                SemanticsActions.OnClick !in it.config
            },
        )
        composeRule.onNodeWithTag(SPLASH_TAG).performClickSafely()
        assertNull(finished)
    }

    @Test
    fun appLaunch_brandedSplashOnColdStart_repeatLaunchHasASkipActionAndATapSkips() {
        var finished: Boolean? = null
        composeRule.setContent { SplashScreen(false, { finished = it }, reduceMotion = true) }
        val node = composeRule.onNodeWithTag(SPLASH_TAG)
        node.assertHasClickAction()
        val action = node.fetchSemanticsNode().config[SemanticsActions.OnClick]
        assertEquals("Skip", action.label)
        node.performClick()
        assertEquals(false, finished) // skipped, not a complete play
    }

    @Test
    fun appLaunch_brandedSplashOnColdStart_reduceMotionOnFirstLaunch() {
        var finished: Boolean? = null
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { SplashScreen(true, { finished = it }, reduceMotion = true) }
        composeRule.mainClock.advanceTimeBy(2_400)
        assertNull(finished)
        composeRule.onNodeWithTag(SPLASH_TAG).performClickSafely() // a tap does not interrupt
        assertNull(finished)
        composeRule.mainClock.advanceTimeBy(200)
        assertEquals(true, finished) // 2.5 s is a complete play
    }

    @Test
    fun appLaunch_brandedSplashOnColdStart_reduceMotionOnRepeatLaunch() {
        var finished: Boolean? = null
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { SplashScreen(false, { finished = it }, reduceMotion = true) }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onNodeWithTag(SPLASH_TAG).performClick()
        assertEquals(false, finished) // a tap goes on at once
    }

    @Test
    fun appLaunch_brandedSplashOnColdStart_animationCannotBePlayedOnFirstLaunch() {
        var finished: Boolean? = null
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { SplashScreen(true, { finished = it }, animationAvailable = false) }
        composeRule.mainClock.advanceTimeBy(SplashTiming.STATIC_FALLBACK_MILLIS / 2L)
        composeRule.onNodeWithTag(SPLASH_TAG).performClickSafely()
        composeRule.mainClock.advanceTimeByFrame()
        assertNull(finished) // the first launch ignores taps
        composeRule.mainClock.advanceTimeBy(SplashTiming.STATIC_FALLBACK_MILLIS / 2L + 100L)
        assertEquals(true, finished) // counts as a complete play
    }

    @Test
    fun appLaunch_brandedSplashOnColdStart_theSplashHasOneLabelledElement() {
        composeRule.setContent { SplashScreen(true, {}, reduceMotion = true) }
        val label =
            composeRule
                .onNodeWithTag(
                    SPLASH_TAG,
                ).fetchSemanticsNode()
                .config[SemanticsProperties.ContentDescription]
        assertEquals(listOf("RoomPlannerAR"), label)
    }

    // --- Loading ---

    @Test
    fun appLaunch_launchLoadingState_loadingLight() = snapshot("launch_loading_light") { LaunchLoadingScreen() }

    @Test
    fun appLaunch_launchLoadingState_loadingDark() =
        snapshot(
            "launch_loading_dark",
            dark = true,
        ) { LaunchLoadingScreen() }

    @Test
    fun appLaunch_launchLoadingState_loadingHasNoButtons() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { RoomPlannerTheme { LaunchLoadingScreen() } }
        composeRule.onNode(hasClickAction()).assertDoesNotExistCompat()
    }

    // --- Error ---

    @Test
    fun appLaunch_launchErrorStateWithoutCachedCatalog_errorLight() =
        snapshot("launch_error_light") { LaunchErrorScreen({}, {}) }

    @Test
    fun appLaunch_launchErrorStateWithoutCachedCatalog_errorDark() =
        snapshot("launch_error_dark", dark = true) { LaunchErrorScreen({}, {}) }

    @Test
    fun appLaunch_launchScreensSupportLargeText_largestFontOnTheErrorScreen() =
        snapshot("launch_error_font200", fontScale = 2f) { LaunchErrorScreen({}, {}) }

    @Test
    fun appLaunch_launchScreensSupportLargeText_contentDoesNotFitTheScreenAndBothButtonsAreReachable() {
        composeRule.setContent { Themed(dark = true, fontScale = 2f) { LaunchErrorScreen({}, {}) } }
        composeRule.onNodeWithText("Retry").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Continue").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun appLaunch_launchErrorStateWithoutCachedCatalog_retryAndContinueCallBack() {
        var retry = 0
        var proceed = 0
        composeRule.setContent { RoomPlannerTheme { LaunchErrorScreen({ retry++ }, { proceed++ }) } }
        composeRule.onNodeWithText("Something went wrong").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        composeRule.onNodeWithText("Continue").performClick()
        assertEquals(1, retry)
        assertEquals(1, proceed)
    }

    // --- Offline ---

    @Test
    fun appLaunch_launchOfflineStateWithoutCachedCatalog_offlineLight() =
        snapshot("launch_offline_light") { LaunchOfflineScreen({}, {}) }

    @Test
    fun appLaunch_launchOfflineStateWithoutCachedCatalog_offlineDark() =
        snapshot("launch_offline_dark", dark = true) { LaunchOfflineScreen({}, {}) }

    @Test
    fun appLaunch_launchOfflineStateWithoutCachedCatalog_retryShowsASpinnerInTheButtonWhileStillOffline() =
        snapshot("launch_offline_retrying") { LaunchOfflineScreen({}, {}, retrying = true) }

    @Test
    fun appLaunch_launchScreensSupportLargeText_largestFontOnTheOfflineScreen() =
        snapshot("launch_offline_font200_dark", dark = true, fontScale = 2f) { LaunchOfflineScreen({}, {}) }

    @Test
    fun appLaunch_launchScreensSupportLargeText_offlineWithTheLostBannerAtTheLargestFontKeepsContentBelowIt() {
        val insets = TopBannerInsetState()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Themed(dark = false, fontScale = 2f) {
                CompositionLocalProvider(LocalTopBannerInset provides insets) {
                    LaunchOfflineScreen({}, {})
                    ConnectionBannerHost(kind = BannerKind.Lost, insets = insets, safeTop = 24.dp, reduceMotion = true)
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(SNAPSHOT_SETTLE_MILLIS)
        composeRule.onRoot().captureRoboImage("src/test/snapshots/launch_offline_banner_font200.png")
        val bannerBottom = insets.bannerBottom
        assertTrue("the banner is measured", bannerBottom > 0.dp)
        val titleTop = composeRule.onNodeWithText("No internet connection").getUnclippedBoundsInRoot().top
        assertTrue("title $titleTop must start below the banner $bannerBottom", titleTop >= bannerBottom)
    }

    @Test
    fun appLaunch_launchOfflineStateWithoutCachedCatalog_noBannerLeavesTheNormalSafeAreaTop() {
        val insets = TopBannerInsetState()
        composeRule.setContent {
            RoomPlannerTheme {
                CompositionLocalProvider(
                    LocalTopBannerInset provides insets,
                ) { LaunchOfflineScreen({}, {}) }
            }
        }
        assertEquals(0.dp, insets.bannerBottom)
    }

    // --- Forced update ---

    @Test
    fun appLaunch_forcedUpdateBlocksTheApp_forcedLight() = snapshot("launch_forced_light") { ForcedUpdateScreen({}) }

    @Test
    fun appLaunch_forcedUpdateBlocksTheApp_forcedDark() =
        snapshot("launch_forced_dark", dark = true) {
            ForcedUpdateScreen({})
        }

    @Test
    fun appLaunch_launchScreensSupportLargeText_largestFontOnTheForcedUpdateScreen() =
        snapshot("launch_forced_font200", fontScale = 2f) { ForcedUpdateScreen({}) }

    @Test
    fun appLaunch_forcedUpdateBlocksTheApp_onlyOneActionAndNoWayToClose() {
        var updates = 0
        composeRule.setContent { RoomPlannerTheme { ForcedUpdateScreen({ updates++ }) } }
        composeRule.onNodeWithText("Update required").assertIsDisplayed()
        assertEquals(1, composeRule.onAllNodesCount(hasClickAction()))
        composeRule.onNodeWithText("Update").performClick()
        assertEquals(1, updates)
    }

    // --- Soft update dialog ---

    private fun dialogSnapshot(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) = snapshot(name, dark, fontScale) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim), contentAlignment = Alignment.Center) {
            SoftUpdateDialogContent({}, {})
        }
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_dialogLight() = dialogSnapshot("launch_soft_light")

    @Test
    fun appLaunch_softUpdateCanBePostponed_dialogDark() = dialogSnapshot("launch_soft_dark", dark = true)

    @Test
    fun appLaunch_launchScreensSupportLargeText_largestFontOnTheSoftUpdateDialogStacksTheActions() =
        dialogSnapshot("launch_soft_font200", fontScale = 2f)

    @Test
    fun appLaunch_softUpdateCanBePostponed_actionsAreComposedInTheVisibleOrder() {
        composeRule.setContent { Themed(false, 1f) { SoftUpdateDialogContent({}, {}) } }
        val later = composeRule.onNodeWithText("Later").getUnclippedBoundsInRoot()
        val update = composeRule.onNodeWithText("Update").getUnclippedBoundsInRoot()
        assertTrue("side by side: Later is left of Update", later.left < update.left)
        assertEquals(later.top, update.top)
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_stackedActionsAreUpdateOverLater() {
        composeRule.setContent { Themed(false, 2f) { SoftUpdateDialogContent({}, {}) } }
        val later = composeRule.onNodeWithText("Later").getUnclippedBoundsInRoot()
        val update = composeRule.onNodeWithText("Update").getUnclippedBoundsInRoot()
        assertTrue("stacked: Update above Later", update.top < later.top)
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_buttonsCallBack() {
        var later = 0
        var update = 0
        composeRule.setContent { RoomPlannerTheme { SoftUpdateDialogContent({ update++ }, { later++ }) } }
        composeRule.onNodeWithText("Later").performClick()
        composeRule.onNodeWithText("Update").performClick()
        assertEquals(1, later)
        assertEquals(1, update)
        assertFalse(composeRule.onAllNodesCount(hasClickAction()) != 2)
    }

    private companion object {
        const val CONTRAST_OFFSET = 0.05f
        const val MIN_TEXT_CONTRAST = 4.5f // WCAG AA for normal text
        const val SNAPSHOT_SETTLE_MILLIS = 400L
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteraction.performClickSafely() =
    try {
        performClick()
    } catch (
        @Suppress("SwallowedException") failure: AssertionError,
    ) {
        this // a node without a click action cannot be clicked: the splash has none on the first launch
    }

private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertDoesNotExistCompat() = assertDoesNotExist()

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesCount(
    matcher: androidx.compose.ui.test.SemanticsMatcher,
): Int = onAllNodes(matcher).fetchSemanticsNodes().size
