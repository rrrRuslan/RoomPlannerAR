package com.roomplannerar.core.data.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StartFlowTest {
    private val flow = StartFlow()

    @Test
    fun appLaunch_launchRouting_theAnswerLeadsToWhatCameAfterTheRequest() {
        assertNull(flow.stage.value)
        flow.onLaunchFinished(PostLaunchTarget.Consent(PostLaunchTarget.Onboarding))
        flow.onConsentAnswered()
        assertEquals(PostLaunchTarget.Onboarding, flow.stage.value)
        // A second report of the same answer changes nothing.
        flow.onConsentAnswered()
        assertEquals(PostLaunchTarget.Onboarding, flow.stage.value)
        flow.onOnboardingFinished()
        assertEquals(PostLaunchTarget.Home, flow.stage.value)
    }

    @Test
    fun onboarding_onboardingCompletionIsRecordedOnlyOnFinish_closedAndOpenedAgainStartsFromTheIntro() {
        assertEquals(OnboardingStep.Intro, flow.onboardingStep.value)
        flow.showOnboardingStep(OnboardingStep.Tips())
        flow.onNewActivity()
        assertEquals(OnboardingStep.Intro, flow.onboardingStep.value)
    }
}
