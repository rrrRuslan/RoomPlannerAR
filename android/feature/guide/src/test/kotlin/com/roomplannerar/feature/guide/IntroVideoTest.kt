package com.roomplannerar.feature.guide

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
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
import java.time.Duration

private val Topics = listOf(topicJson(1, "First"), topicJson(2, "Second"))

private object Touch : InputModeManager {
    override val inputMode = InputMode.Touch

    override fun requestInputMode(inputMode: InputMode) = false
}

/** The intro video of onboarding: the player of the guide with one topic, over its real navigation arguments. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class IntroVideoTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var env: GuideTestEnv
    private var skipped = 0
    private var back = 0
    private var unavailable = 0

    private val player get() = env.players.last()

    /** As the forced update screen does to what it covers. */
    private var covered by mutableStateOf(false)

    @After
    fun close() = env.close()

    private fun show(
        snapshot: LaunchSnapshot = guideSnapshot(Topics),
        online: Boolean = true,
        topic: Int = 1,
    ) {
        env = GuideTestEnv(folder.root, snapshot)
        env.connectivity.isOnline.value = online
        composeRule.setContent {
            RoomPlannerTheme {
                val below = rememberLifecycleOwner(if (covered) Lifecycle.State.CREATED else Lifecycle.State.RESUMED)
                CompositionLocalProvider(LocalInputModeManager provides Touch, LocalLifecycleOwner provides below) {
                    IntroVideoHost(topicId(topic), { skipped++ }, { back++ }, { unavailable++ }) {
                        viewModel(
                            factory =
                                viewModelFactory {
                                    initializer {
                                        env.playerViewModel(
                                            createSavedStateHandle(),
                                        )
                                    }
                                },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun after(seconds: Long) {
        composeRule.runOnUiThread { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds)) }
        composeRule.waitForIdle()
    }

    private fun video(change: FakeVideoPlayer.() -> Unit) {
        composeRule.runOnUiThread { player.change() }
        composeRule.waitForIdle()
    }

    private fun skip() {
        composeRule.onNodeWithText("Skip").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
    }

    private fun assertNoOtherTopics() {
        listOf("Full screen", "Previous topic", "Next topic", "Topic 1 of 2", "Back").forEach {
            composeRule.onNodeWithContentDescription(it).assertDoesNotExist()
        }
        composeRule.onNodeWithText("Second").assertDoesNotExist()
        composeRule.onNodeWithText("1 of 2").assertDoesNotExist()
    }

    @Test
    fun onboarding_introVideoDuringOnboarding_videoPlaysWithNetwork() {
        show()
        after(3)
        composeRule.onNodeWithText("First").assertIsDisplayed()
        assertEquals("https://api.roomplannerar.invalid/video/1", player.loads.single().url)
        assertTrue(player.playing)
        assertNoOtherTopics()
    }

    @Test
    fun onboarding_introVideoDuringOnboarding_noFullScreenInOnboarding() {
        show()
        video { frame() }
        after(3)
        composeRule.onNodeWithContentDescription("Video: First").performClick()
        composeRule.waitForIdle()
        assertNoOtherTopics()
        composeRule.onNodeWithText("Skip").assertIsDisplayed()
    }

    @Test
    fun onboarding_introVideoDuringOnboarding_introVideoEnds() {
        show()
        video {
            frame()
            send(VideoEvent.Ended)
        }
        after(3)
        composeRule.onNodeWithContentDescription("Play again").assertIsDisplayed()
        composeRule.onNodeWithText("First").assertIsDisplayed()
        composeRule.onNodeWithText("Skip").assertIsDisplayed()
        assertEquals(0, skipped) // only "Skip" goes on
        assertNoOtherTopics()
    }

    @Test
    fun onboarding_introVideoDuringOnboarding_skipContinuesOnboarding() {
        show()
        after(3)
        skip()
        assertEquals(1, skipped)
        assertFalse(player.playing)
    }

    @Test
    fun onboarding_introVideoDuringOnboarding_skipBeforeTheStartKeepsItFromStarting() {
        show()
        skip()
        after(3)
        assertFalse(player.playing)
    }

    @Test
    fun onboarding_introVideoDuringOnboarding_introVideoOffline() {
        show(online = false)
        composeRule.onNodeWithText("Retry").assertIsDisplayed()
        composeRule.onNodeWithText("Skip").assertIsDisplayed()
        composeRule.runOnUiThread { env.connectivity.isOnline.value = true }
        composeRule.waitForIdle()
        assertTrue(player.playing)
        skip()
        assertEquals(1, skipped)
    }

    @Test
    fun onboarding_introVideoDuringOnboarding_videoFailsToPlay() {
        show()
        video { send(VideoEvent.Failed(refused = true)) }
        composeRule.onNodeWithText("Retry").assertIsDisplayed()
        skip()
        assertEquals(1, skipped)
    }

    @Test
    fun onboarding_introVideoDuringOnboarding_androidBackOnTheIntroVideo() {
        show()
        after(3)
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertEquals(1, back)
        assertFalse(player.playing)
    }

    private fun assertStaysStopped(hide: () -> Unit) {
        show()
        video { frame() }
        after(3)
        assertTrue(player.playing)
        hide()
        composeRule.waitForIdle()
        after(3)
        assertFalse(player.playing)
    }

    @Test
    fun onboarding_introVideoDuringOnboarding_nothingPlaysInTheBackground() =
        assertStaysStopped { composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED) }

    @Test
    fun onboarding_introVideoDuringOnboarding_nothingPlaysUnderAForcedUpdate() {
        assertStaysStopped { covered = true }
        covered = false
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Skip").assertIsDisplayed()
        assertEquals(0, skipped)
    }

    @Test
    fun onboarding_introVideoDuringOnboarding_theTopicIsNoLongerThere() {
        show(topic = 9)
        composeRule.onNodeWithText("Skip").assertIsDisplayed()
        assertEquals(1, unavailable)
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun onboarding_oneTimeScreensSupportLargeText_skipStaysWithTheLargestFont() {
        RuntimeEnvironment.setFontScale(2f)
        show(online = false)
        skip()
        assertEquals(1, skipped)
    }
}
