package com.roomplannerar.feature.launch

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.data.connectivity.ConnectionBanner
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.ui.banner.BannerKind
import com.roomplannerar.core.ui.banner.ConnectionBannerHost
import com.roomplannerar.core.ui.banner.LocalTopBannerInset
import com.roomplannerar.core.ui.banner.TopBannerInsetState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Compose UI test of "Connection banners wait for the launch splash": the real splash screen, the real launch
 * view model and banner controller, and the real banner overlay on one virtual clock.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LaunchSplashBannerUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val scheduler = TestCoroutineScheduler()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher(scheduler))

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun start(online: Boolean): Rig {
        val rig = Rig(scheduler, online)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            RoomPlannerTheme {
                val insets = remember { TopBannerInsetState() }
                val state by rig.viewModel.uiState.collectAsState()
                val banner by rig.controller.banner.collectAsState()
                CompositionLocalProvider(LocalTopBannerInset provides insets) {
                    Box(Modifier.fillMaxSize()) {
                        LaunchScreen(state, rig.viewModel::onAction, SnackbarHostState())
                        ConnectionBannerHost(
                            kind = if (banner == ConnectionBanner.Lost) BannerKind.Lost else null,
                            insets = insets,
                            safeTop = 24.dp,
                            reduceMotion = true,
                        )
                    }
                }
            }
        }
        return rig
    }

    /** Moves the shared virtual clock and the composition by the same time. */
    private fun advance(millis: Long) {
        scheduler.advanceTimeBy(millis)
        scheduler.runCurrent()
        composeRule.mainClock.advanceTimeBy(millis)
    }

    private fun lostBannerShown() = composeRule.onAllNodesWithTextCount("Internet connection lost") > 0

    private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onAllNodesWithTextCount(text: String) =
        onAllNodes(
            androidx.compose.ui.test
                .hasText(text),
        ).fetchSemanticsNodes().size

    @Test
    fun connectivity_connectionBannersWaitForTheLaunchSplash_offlineSplashLongerThanTwoSeconds() {
        start(online = false)
        advance(5_000)
        composeRule.onNodeWithTag(SPLASH_TAG).assertExistsCompat()
        check(!lostBannerShown()) { "no banner during the splash" }
        composeRule.onNodeWithTag(SPLASH_TAG).performClick() // the splash ends
        advance(100)
        check(lostBannerShown()) { "the banner appears right after the splash" }
    }

    @Test
    fun connectivity_connectionBannersWaitForTheLaunchSplash_splashEndsBeforeTwoSecondsOffline() {
        start(online = false)
        advance(1_000)
        composeRule.onNodeWithTag(SPLASH_TAG).performClick()
        advance(500)
        check(!lostBannerShown()) { "less than 2 s without a connection" }
        advance(600)
        check(lostBannerShown()) { "the banner appears 2 s after the connection was lost" }
        composeRule.onNodeWithText("Internet connection lost").assertExistsCompat()
    }

    @Test
    fun connectivity_connectionBannersWaitForTheLaunchSplash_connectionReturnsDuringTheSplash() {
        val rig = start(online = false)
        advance(3_000)
        rig.online.value = true
        advance(1_000)
        composeRule.onNodeWithTag(SPLASH_TAG).performClick()
        advance(6_000)
        check(!lostBannerShown()) { "no lost banner" }
        check(composeRule.onAllNodesWithTextCount("Internet connection restored") == 0) { "no restored banner" }
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertExistsCompat() = assertExists()
