package com.roomplannerar.core.data.launch

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** Where onboarding is. It lives with the process: after the process dies onboarding starts from the intro. */
sealed interface OnboardingStep {
    data object Intro : OnboardingStep

    data class Video(
        val topicId: String,
    ) : OnboardingStep

    /** [videoTopicId] is the video the tips came after, for "Back"; null when there was none. */
    data class Tips(
        val videoTopicId: String? = null,
    ) : OnboardingStep
}

/** What the app shows once the launch screens are done: consent, then onboarding or the main screen. */
@Singleton
class StartFlow
    @Inject
    constructor() {
        private val stageState = MutableStateFlow<PostLaunchTarget?>(null)

        /** Null while the launch screens are up. */
        val stage: StateFlow<PostLaunchTarget?> = stageState.asStateFlow()

        private val stepState = MutableStateFlow<OnboardingStep>(OnboardingStep.Intro)
        val onboardingStep: StateFlow<OnboardingStep> = stepState.asStateFlow()

        fun onLaunchFinished(target: PostLaunchTarget) {
            stageState.value = target
        }

        fun onConsentAnswered() {
            stageState.update { (it as? PostLaunchTarget.Consent)?.then ?: it }
        }

        fun showOnboardingStep(step: OnboardingStep) {
            stepState.value = step
        }

        fun onOnboardingFinished() {
            stageState.value = PostLaunchTarget.Home
        }

        /** The app was closed and opened again while the process lived on: interrupted onboarding starts over. */
        fun onNewActivity() {
            stepState.value = OnboardingStep.Intro
        }
    }
