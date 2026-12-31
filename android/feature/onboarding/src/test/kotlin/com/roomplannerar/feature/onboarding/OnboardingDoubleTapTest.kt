package com.roomplannerar.feature.onboarding

import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.roomplannerar.core.data.launch.OnboardingStep
import com.roomplannerar.core.data.launch.PostLaunchTarget
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The second tap of a double tap lands where the next step has its button: it must not press it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi")
class OnboardingDoubleTapTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var env = OnboardingTestEnv()

    private fun show() {
        env.flow.onLaunchFinished(PostLaunchTarget.Onboarding)
        val viewModel = env.viewModel()
        composeRule.setContent {
            RoomPlannerTheme {
                OnboardingRoute(
                    video = { _, onSkip, _, _ ->
                        // The whole screen is "Skip": wherever the second tap lands, it is on it.
                        Box(Modifier.fillMaxSize().clickable(onClick = onSkip)) { Text("video") }
                    },
                    viewModel = viewModel,
                )
            }
        }
        settle()
    }

    private fun settle() {
        composeRule.mainClock.advanceTimeBy(SETTLED)
        composeRule.waitForIdle()
    }

    private fun bottomButton(): Offset =
        composeRule
            .onNodeWithText("Continue")
            .fetchSemanticsNode()
            .boundsInRoot.center

    private fun doubleTap(point: Offset) {
        composeRule.mainClock.autoAdvance = false
        composeRule.onRoot().performTouchInput { click(point) }
        composeRule.mainClock.advanceTimeBy(SECOND_TAP)
        composeRule.onRoot().performTouchInput { click(point) }
        composeRule.mainClock.autoAdvance = true
        settle()
    }

    private fun disableAnimations() =
        Settings.Global.putFloat(
            RuntimeEnvironment.getApplication().contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )

    private fun doubleContinueOnTheIntro() {
        show()
        doubleTap(bottomButton())
        assertEquals(OnboardingStep.Video(topicId(1)), env.flow.onboardingStep.value)
    }

    private fun doubleSkip() {
        show()
        val button = bottomButton()
        composeRule.onRoot().performTouchInput { click(button) }
        settle()
        doubleTap(button)
        assertEquals(OnboardingStep.Tips(topicId(1)), env.flow.onboardingStep.value)
        assertEquals(0, env.completed.writes)
    }

    @Test
    fun onboarding_onboardingCompletionIsRecordedOnlyOnFinish_doubleContinueKeepsTheIntroVideo() =
        doubleContinueOnTheIntro()

    @Test
    fun onboarding_onboardingCompletionIsRecordedOnlyOnFinish_doubleSkipDoesNotCompleteOnboarding() = doubleSkip()

    @Test
    fun onboarding_onboardingCompletionIsRecordedOnlyOnFinish_doubleContinueWithoutAGuideKeepsTheTips() {
        env = OnboardingTestEnv(initial = null)
        show()
        doubleTap(bottomButton())
        assertEquals(OnboardingStep.Tips(), env.flow.onboardingStep.value)
        assertEquals(0, env.completed.writes)
    }

    @Test
    fun onboarding_onboardingCompletionIsRecordedOnlyOnFinish_doubleContinueWithAnimationsOff() {
        disableAnimations()
        doubleContinueOnTheIntro()
    }

    @Test
    fun onboarding_onboardingCompletionIsRecordedOnlyOnFinish_doubleSkipWithAnimationsOff() {
        disableAnimations()
        doubleSkip()
    }

    /** A screen reader presses through semantics, not through touches: it is never held back. */
    @Test
    fun onboarding_oneTimeScreensSupportLargeText_theScreenReaderIsNotHeldBack() {
        env.flow.onLaunchFinished(PostLaunchTarget.Onboarding)
        val viewModel = env.viewModel()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            RoomPlannerTheme { OnboardingRoute(video = { _, _, _, _ -> }, viewModel = viewModel) }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule
            .onNodeWithText("Continue")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(OnboardingStep.Video(topicId(1)), env.flow.onboardingStep.value)
    }

    private companion object {
        const val SECOND_TAP = 100L
        const val SETTLED = 1_000L
    }
}
