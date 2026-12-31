package com.roomplannerar.feature.onboarding

import app.cash.turbine.test
import com.roomplannerar.core.data.launch.OnboardingStep
import com.roomplannerar.core.data.launch.PostLaunchTarget
import com.roomplannerar.core.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OnboardingViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @Test
    fun onboarding_firstLaunchIntroScreen_introLeadsToTheIntroVideo() =
        runTest {
            // Scans stand first in the document: the video is the first topic of Designs.
            val env = OnboardingTestEnv(snapshot(topic(1, "scans"), topic(2), topic(3)))
            val viewModel = env.viewModel()
            viewModel.step.test {
                assertEquals(OnboardingStep.Intro, awaitItem())
                viewModel.onIntroContinue()
                assertEquals(OnboardingStep.Video(topicId(2)), awaitItem())
            }
        }

    @Test
    fun onboarding_firstLaunchIntroScreen_guideContentIsUnavailable() {
        val without =
            listOf(
                null, // neither from the network nor from the cache
                snapshot(),
                snapshot(topic(1, "scans")),
                snapshot(topic(1, title = " ")),
                snapshot(topic(1, video = "http://api.roomplannerar.invalid/video/1")),
            )
        without.forEach { content ->
            val viewModel = OnboardingTestEnv(content).viewModel()
            viewModel.onIntroContinue()
            assertEquals(OnboardingStep.Tips(), viewModel.step.value)
        }
    }

    @Test
    fun onboarding_introVideoDuringOnboarding_skipContinuesOnboarding() {
        val viewModel = OnboardingTestEnv().viewModel()
        viewModel.onIntroContinue()
        viewModel.onSkipVideo()
        assertEquals(OnboardingStep.Tips(topicId(1)), viewModel.step.value)
    }

    @Test
    fun onboarding_firstLaunchIntroScreen_theVideoTopicIsGone() {
        val viewModel = OnboardingTestEnv().viewModel()
        viewModel.onIntroContinue()
        viewModel.onVideoUnavailable()
        assertEquals(OnboardingStep.Tips(), viewModel.step.value)
    }

    @Test
    fun onboarding_introVideoDuringOnboarding_androidBackOnTheIntroVideo() {
        val env = OnboardingTestEnv()
        val viewModel = env.viewModel()
        viewModel.onIntroContinue()
        viewModel.onVideoBack()
        assertEquals(OnboardingStep.Intro, viewModel.step.value)
        assertFalse(env.completed.value)
    }

    @Test
    fun onboarding_usageTipsConfirmationCompletesOnboarding_androidBackOnTheTipsScreen() {
        val env = OnboardingTestEnv()
        val viewModel = env.viewModel()
        viewModel.onIntroContinue()
        viewModel.onSkipVideo()
        viewModel.onTipsBack()
        assertEquals(OnboardingStep.Video(topicId(1)), viewModel.step.value)

        val noVideo = OnboardingTestEnv(snapshot()).viewModel()
        noVideo.onIntroContinue()
        noVideo.onTipsBack()
        assertEquals(OnboardingStep.Intro, noVideo.step.value)
        assertFalse(env.completed.value)
    }

    @Test
    fun onboarding_usageTipsConfirmationCompletesOnboarding_continueCompletesOnboarding() {
        val env = OnboardingTestEnv()
        env.flow.onLaunchFinished(PostLaunchTarget.Onboarding)
        val viewModel = env.viewModel()
        viewModel.onIntroContinue()
        viewModel.onSkipVideo()
        viewModel.onTipsContinue()
        viewModel.onTipsContinue()
        assertTrue(env.completed.value)
        assertEquals(1, env.completed.writes)
        assertEquals(PostLaunchTarget.Home, env.flow.stage.value)
    }

    @Test
    fun onboarding_onboardingCompletionIsRecordedOnlyOnFinish_interruptedAfterTheIntroVideo() {
        val env = OnboardingTestEnv()
        env.flow.onLaunchFinished(PostLaunchTarget.Onboarding)
        val viewModel = env.viewModel()
        viewModel.onIntroContinue()
        viewModel.onSkipVideo()
        // An action of another step, as a late tap, writes nothing either.
        viewModel.onIntroContinue()
        assertEquals(0, env.completed.writes)
    }

    @Test
    fun onboarding_onboardingCompletionIsRecordedOnlyOnFinish_completionMarkCannotBeSaved() {
        val env = OnboardingTestEnv()
        env.completed.fails = true
        env.flow.onLaunchFinished(PostLaunchTarget.Onboarding)
        val viewModel = env.viewModel()
        viewModel.onTipsContinue() // not on the tips: nothing
        assertNull(
            env.flow.stage.value
                .takeIf { it == PostLaunchTarget.Home },
        )
        viewModel.onIntroContinue()
        viewModel.onSkipVideo()
        viewModel.onTipsContinue()
        assertEquals(PostLaunchTarget.Home, env.flow.stage.value)
        assertFalse(env.completed.value)
    }

    @Test
    fun onboarding_usageTipsConfirmationCompletesOnboarding_tipsConfirmationOffline() {
        // Offline on the first launch: there is no guide, and nothing is requested.
        val env = OnboardingTestEnv(initial = null)
        env.flow.onLaunchFinished(PostLaunchTarget.Onboarding)
        val viewModel = env.viewModel()
        viewModel.onIntroContinue()
        viewModel.onTipsContinue()
        assertTrue(env.completed.value)
        assertEquals(PostLaunchTarget.Home, env.flow.stage.value)
    }
}
