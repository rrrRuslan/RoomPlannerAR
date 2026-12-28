package com.roomplannerar.feature.guide

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.os.Looper
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.media3.ui.PlayerControlView
import androidx.media3.ui.PlayerView
import androidx.test.core.app.ApplicationProvider
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.ui.banner.LocalTopBannerInset
import com.roomplannerar.core.ui.banner.TopBannerInsetState
import com.roomplannerar.feature.guide.player.VideoEvent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.time.Duration

private val Topics = listOf(topicJson(1, "First"), topicJson(2, "Second"), topicJson(3, "Third"))

private object TouchInput : InputModeManager {
    override val inputMode = InputMode.Touch

    override fun requestInputMode(inputMode: InputMode) = false
}

/** The player as the user meets it: pages, buttons, full screen, and what a screen reader gets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlayerRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var env: GuideTestEnv
    private val banner = TopBannerInsetState()

    private val player get() = env.players.last()

    @After
    fun close() = env.close()

    private fun show(
        snapshot: LaunchSnapshot = guideSnapshot(Topics),
        online: Boolean = true,
    ) {
        env = GuideTestEnv(folder.root, snapshot)
        env.connectivity.isOnline.value = online
        val viewModel = env.viewModel()
        composeRule.setContent {
            RoomPlannerTheme {
                CompositionLocalProvider(
                    LocalTopBannerInset provides banner,
                    // Robolectric reports a keyboard, which keeps the controls of the video by itself.
                    LocalInputModeManager provides TouchInput,
                ) {
                    GuideHost(onClose = {}, viewModel = viewModel) { id -> remember(id) { env.playerViewModel(id) } }
                }
            }
        }
    }

    private fun press(text: String) {
        composeRule.onNodeWithText(text).performClick()
        composeRule.waitForIdle()
    }

    private fun tap(description: String) {
        composeRule.onNodeWithContentDescription(description).performClick()
        composeRule.waitForIdle()
    }

    private fun back() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    private fun after(seconds: Long) {
        composeRule.runOnUiThread { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds)) }
        composeRule.waitForIdle()
    }

    private fun firstFrame() {
        composeRule.runOnUiThread { player.frame() }
        composeRule.waitForIdle()
    }

    private fun says(value: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value)

    private fun screenReader() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setTouchExplorationEnabled(true)
    }

    private fun service(id: String) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val info = AccessibilityServiceInfo()
        ReflectionHelpers.callInstanceMethod<Unit>(
            info,
            "setComponentName",
            ReflectionHelpers.ClassParameter.from(ComponentName::class.java, ComponentName.unflattenFromString(id)),
        )
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setEnabledAccessibilityServiceList(listOf(info))
    }

    /** The controls of a playing video hide after 2 s, unless a reader or a switch is in use. */
    private fun controlsAfterAWhile() {
        show()
        press("First")
        firstFrame()
        after(2)
        after(3)
    }

    @Test
    fun userGuide_guidePlayerNavigation_firstAndLastTopic() {
        show()
        press("First")
        composeRule.onNodeWithContentDescription("Previous topic").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Next topic").assertIsEnabled()

        tap("Next topic")
        tap("Next topic")

        composeRule.onNodeWithContentDescription("3 of 3").assertExists()
        composeRule.onNodeWithContentDescription("Next topic").assertIsNotEnabled()
        assertTrue(
            player.loads
                .last()
                .url
                .endsWith("/3"),
        )
        tap("Previous topic")
        composeRule.onNodeWithContentDescription("2 of 3").assertExists()
    }

    @Test
    fun userGuide_guidePlayerNavigation_swipeToTheNextTopic() {
        show()
        press("First")

        composeRule.onNodeWithText("First").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Second").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("2 of 3").assertExists()
        assertTrue(
            player.loads
                .last()
                .url
                .endsWith("/2"),
        )
    }

    @Test
    fun userGuide_guidePlayerNavigation_backStopsTheVideoAndShowsTheMenu() {
        show()
        press("First")
        firstFrame()
        after(2)
        assertTrue(player.playing)

        back()

        composeRule.onNodeWithText("User Guide").assertExists()
        assertEquals(false, player.playing)
    }

    @Test
    fun userGuide_guideVideoAdvancesToTheNextTopic_thePagesTurnByThemselves() {
        show()
        press("First")
        firstFrame()
        after(2)

        composeRule.runOnUiThread { player.send(VideoEvent.Ended) }
        after(2)

        composeRule.onNodeWithContentDescription("2 of 3").assertExists()
        assertTrue(
            player.loads
                .last()
                .url
                .endsWith("/2"),
        )
    }

    @Test
    fun userGuide_guideVideoAdvancesToTheNextTopic_aFingerDuringTheTurnDoesNotStopThePlayer() {
        show()
        press("First")
        firstFrame()
        after(2)
        composeRule.runOnUiThread { player.send(VideoEvent.Ended) }
        composeRule.mainClock.autoAdvance = false
        after(2)
        composeRule.mainClock.advanceTimeBy(64) // the pages are on the way

        composeRule.onNode(hasScrollToIndexAction()).performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.onNode(hasScrollToIndexAction()).performTouchInput { up() }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("1 of 3").assertExists()
        composeRule.onNodeWithContentDescription("Video: First").assert(says("Playing"))
    }

    @Test
    fun userGuide_guideScreensAreAccessible_aSwitchKeepsTheControls() {
        service("com.google.android.accessibility.switchaccess/.SwitchAccessService")
        controlsAfterAWhile()
        composeRule.onNodeWithContentDescription("Pause").assertExists()
    }

    @Test
    fun userGuide_guideScreensAreAccessible_aPasswordManagerDoesNotKeepTheControls() {
        service("com.example.passwords/.FillService")
        controlsAfterAWhile()
        composeRule.onNodeWithContentDescription("Pause").assertDoesNotExist()
    }

    @Test
    fun userGuide_guideScreensAreAccessible_fullScreenControlsStayForAScreenReader() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        show()
        val view = PlayerView(context)

        view.keepControls(true)
        assertEquals(0, view.controllerShowTimeoutMs)
        assertFalse(view.controllerHideOnTouch)

        view.keepControls(false)
        assertEquals(PlayerControlView.DEFAULT_SHOW_TIMEOUT_MS, view.controllerShowTimeoutMs)
        assertTrue(view.controllerHideOnTouch)
    }

    private val screenKeptOn
        get() = composeRule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0

    @Test
    fun userGuide_guideVideoPlayback_theScreenStaysOnOnlyWhileTheVideoPlays() {
        show()
        press("First")
        firstFrame()
        assertFalse(screenKeptOn)

        after(2)
        assertTrue(screenKeptOn)

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Video: First").assert(says("Paused"))
        assertFalse(screenKeptOn)
    }

    @Test
    fun userGuide_guideFullScreenVideo_androidBackClosesOnlyFullScreen() {
        show()
        press("Second")
        firstFrame()
        composeRule.onNodeWithContentDescription("Video: Second").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle() // the activation: plays
        tap("Full screen")
        composeRule.onNodeWithContentDescription("Next topic").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Back").assertDoesNotExist()
        assertTrue(player.playing)

        back()

        composeRule.onNodeWithContentDescription("2 of 3").assertExists()
        assertTrue(player.playing)
        assertEquals(1, player.loads.size)
    }

    @Test
    fun userGuide_guideFullScreenVideo_theConnectionBannerStaysInSightAndDark() {
        show()
        composeRule.runOnIdle { assertEquals(false, banner.overMedia) }
        press("First")
        composeRule.runOnIdle {
            assertEquals(true, banner.overMedia)
            assertTrue(banner.inset >= 56.dp)
        }
        firstFrame()
        tap("Video: First")

        tap("Full screen")

        composeRule.runOnIdle {
            assertEquals(64.dp, banner.inset) // and 8 of the banner itself: 72 under the safe area
            assertEquals(true, banner.overMedia)
        }
    }

    @Test
    fun userGuide_guideScreensAreAccessible_theVideoSaysItsStateAndPlaysOnActivation() {
        show()
        press("First")
        val video = composeRule.onNodeWithContentDescription("Video: First")
        video.assert(says("Loading"))
        firstFrame()
        video.assert(says("Paused"))

        video.performSemanticsAction(SemanticsActions.OnClick)
        video.assert(says("Playing"))

        video.performSemanticsAction(SemanticsActions.OnClick)
        video.assert(says("Paused"))
    }

    @Test
    fun userGuide_guideScreensAreAccessible_theTitleAndThePositionAreReadBeforeTheVideo() {
        show()
        press("First")

        fun order(description: String) =
            composeRule
                .onNodeWithContentDescription(description)
                .fetchSemanticsNode()
                .config
                .getOrElse(SemanticsProperties.TraversalIndex) { 0f }

        val title =
            composeRule
                .onNodeWithText("First")
                .fetchSemanticsNode()
                .config[SemanticsProperties.TraversalIndex]
        assertTrue(title < order("1 of 3"))
        assertTrue(order("1 of 3") < order("Video: First"))
    }

    @Test
    fun userGuide_guideScreensAreAccessible_controlsAreThereWithoutTouchingTheVideo() {
        screenReader()
        show()
        press("First")
        firstFrame()
        after(10)

        composeRule.onNodeWithContentDescription("Pause").assertExists()
        composeRule.onNodeWithContentDescription("Full screen").assertExists()
    }

    @Test
    fun userGuide_guideScreensAreAccessible_aChangeOfTopicIsAnnounced() {
        show()
        press("First")
        composeRule.onNodeWithContentDescription("First, 1 of 3").assertDoesNotExist()

        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription("Next topic").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)

        composeRule
            .onNodeWithContentDescription("Second, 2 of 3")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        composeRule.mainClock.advanceTimeBy(3_000)
        composeRule.onNodeWithContentDescription("Second, 2 of 3").assertDoesNotExist()
    }

    @Test
    fun userGuide_guideScreensAreAccessible_aFailureIsAnnounced() {
        composeRule.mainClock.autoAdvance = false
        show(online = false)
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onNodeWithText("First").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)

        composeRule.onNodeWithContentDescription("No internet connection").assertExists()
        composeRule.onNodeWithText("Retry").assertExists()
        composeRule.onNodeWithContentDescription("Play").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Video: First").assertDoesNotExist()
    }

    @Test
    fun userGuide_guideScreensAreAccessible_focusReturnsToTheTopicThePlayerWasOn() {
        screenReader()
        show()
        press("First")
        tap("Next topic")
        tap("Next topic")

        back()
        // The request waits until the screen reader has picked an element of its own.
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Third").assertIsFocused()
        composeRule.onNodeWithText("First").assertIsNotFocused()
    }

    @Test
    fun userGuide_guideScreensAreAccessible_newContentKeepsThePlaceInTheMenu() {
        val many = (1..30).map { topicJson(it, "Topic $it") }
        show(guideSnapshot(many))
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(20)
        composeRule.onNodeWithText("Topic 20").assertIsDisplayed()

        env.data.snapshot.value = guideSnapshot(listOf(topicJson(0, "Brand new")) + many)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Topic 20").assertIsDisplayed()
    }

    @Test
    fun userGuide_guideScreensAreAccessible_largestFontInThePlayerAndFailureStates() {
        RuntimeEnvironment.setFontScale(2f)
        val title = "Model Categories Menu Operations"
        show(guideSnapshot(listOf(topicJson(1, title), topicJson(2, "Save, Manage & Export PDF"))), online = false)
        press(title)

        composeRule.onNodeWithText("Retry").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(title).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Next topic").assertIsDisplayed()
    }
}
