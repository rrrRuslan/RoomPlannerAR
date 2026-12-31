package com.roomplannerar.feature.onboarding

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.roomplannerar.core.data.launch.OnboardingStep
import com.roomplannerar.core.data.launch.PostLaunchTarget
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val SETTLED = 1_000L
private const val INTRO = "Design your room in AR"
private const val TIPS = "Tips for best results"

/** The steps on screen; the video is a stand-in with the two actions of the real one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi")
class OnboardingRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val env = OnboardingTestEnv()
    private var videoBack: () -> Unit = {}

    private val content: @androidx.compose.runtime.Composable () -> Unit = {
        RoomPlannerTheme {
            OnboardingRoute(
                video = { topicId, onSkip, onBack, _ ->
                    videoBack = onBack
                    androidx.activity.compose.BackHandler(onBack = onBack)
                    TextButton(onClick = onSkip) { Text("video $topicId") }
                },
                viewModel = viewModel,
            )
        }
    }

    private val viewModel by lazy { env.viewModel() }

    private fun show() {
        env.flow.onLaunchFinished(PostLaunchTarget.Onboarding)
        composeRule.setContent(content)
    }

    private fun tap(text: String) {
        // A step takes no touches in its first moment.
        composeRule.mainClock.advanceTimeBy(SETTLED)
        composeRule.onNodeWithText(text).performClick()
        composeRule.waitForIdle()
    }

    private fun back() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    private fun assertShown(text: String) {
        composeRule.onNodeWithText(text).assertIsDisplayed()
    }

    @Test
    fun onboarding_firstLaunchIntroScreen_introIsTheFirstOnboardingStep() {
        show()
        assertShown(INTRO)
        assertShown("Place furniture in your room and see how it fits.")
        assertShown("Continue")
    }

    @Test
    fun onboarding_firstLaunchIntroScreen_androidBackOnTheIntro() {
        show()
        back()
        assertShown(INTRO)
        assertFalse(composeRule.activity.isFinishing)
        assertFalse(env.completed.value)
        assertEquals(PostLaunchTarget.Onboarding, env.flow.stage.value)
    }

    @Test
    fun onboarding_usageTipsConfirmationCompletesOnboarding_theStepsAndBackThroughThem() {
        show()
        tap("Continue")
        assertShown("video ${topicId(1)}")
        back()
        assertShown(INTRO)
        tap("Continue")
        tap("video ${topicId(1)}")
        assertShown(TIPS)
        back()
        assertShown("video ${topicId(1)}")
        tap("video ${topicId(1)}")
        tap("Continue")
        assertEquals(PostLaunchTarget.Home, env.flow.stage.value)
    }

    @Test
    fun onboarding_onboardingCompletionIsRecordedOnlyOnFinish_backgroundKeepsTheCurrentStep() {
        show()
        tap("Continue")
        tap("video ${topicId(1)}")
        composeRule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        assertShown(TIPS)
        assertEquals(OnboardingStep.Tips(topicId(1)), env.flow.onboardingStep.value)
    }

    /** The saved state of the screen must not bring a step back: a new process has a new flow, on the intro. */
    @Test
    fun onboarding_onboardingCompletionIsRecordedOnlyOnFinish_processDeathStartsFromTheIntro() {
        var current = env
        var model = env.viewModel()
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent {
            RoomPlannerTheme {
                OnboardingRoute(
                    video = { topicId, onSkip, _, _ -> TextButton(onClick = onSkip) { Text("video $topicId") } },
                    viewModel = model,
                )
            }
        }
        tap("Continue")
        assertShown("video ${topicId(1)}")
        current = OnboardingTestEnv()
        model = current.viewModel()
        restoration.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        assertShown(INTRO)
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun onboarding_oneTimeScreensSupportLargeText_largestFontOnOnboardingScreens() {
        RuntimeEnvironment.setFontScale(2f)
        show()
        // The action stays at the bottom, the rest scrolls.
        assertShown("Continue")
        composeRule.onNodeWithText("Save your designs", substring = true).performScrollTo().assertIsDisplayed()
        tap("Continue")
        tap("video ${topicId(1)}")
        assertShown("Continue")
        composeRule.onNodeWithText("Keep furniture", substring = true).performScrollTo().assertIsDisplayed()
    }
}
