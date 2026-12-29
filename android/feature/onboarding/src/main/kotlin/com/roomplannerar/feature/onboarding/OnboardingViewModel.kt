package com.roomplannerar.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.data.flags.LocalFlag
import com.roomplannerar.core.data.guide.GuideRepository
import com.roomplannerar.core.data.guide.GuideSection
import com.roomplannerar.core.data.guide.GuideState
import com.roomplannerar.core.data.launch.IoDispatcher
import com.roomplannerar.core.data.launch.OnboardingStep
import com.roomplannerar.core.data.launch.StartFlow
import com.roomplannerar.core.data.onboarding.OnboardingCompleted
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * The steps of the first-launch onboarding: the intro, the intro video when there is one, the usage tips. Each action
 * belongs to one step and does nothing on another one, as on a second tap during a transition.
 */
@HiltViewModel
class OnboardingViewModel
    @Inject
    constructor(
        private val flow: StartFlow,
        private val guide: GuideRepository,
        @OnboardingCompleted private val completed: LocalFlag,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) : ViewModel() {
        val step: StateFlow<OnboardingStep> = flow.onboardingStep

        /** A step is being left: the topic is being read, or the completion written. */
        private var busy = false

        fun onIntroContinue() {
            if (busy || step.value != OnboardingStep.Intro) return
            busy = true
            viewModelScope.launch {
                val topic = firstDesignsTopic()
                flow.showOnboardingStep(topic?.let(OnboardingStep::Video) ?: OnboardingStep.Tips())
                busy = false
            }
        }

        /** "Skip". */
        fun onSkipVideo() {
            val video = step.value as? OnboardingStep.Video ?: return
            flow.showOnboardingStep(OnboardingStep.Tips(video.topicId))
        }

        /** The topic is no longer in the guide: on to the tips, as if there had been no video. */
        fun onVideoUnavailable() {
            if (step.value is OnboardingStep.Video) flow.showOnboardingStep(OnboardingStep.Tips())
        }

        fun onVideoBack() {
            if (step.value is OnboardingStep.Video) flow.showOnboardingStep(OnboardingStep.Intro)
        }

        fun onTipsBack() {
            val tips = step.value as? OnboardingStep.Tips ?: return
            if (busy) return
            flow.showOnboardingStep(tips.videoTopicId?.let(OnboardingStep::Video) ?: OnboardingStep.Intro)
        }

        /** Completes onboarding. A mark that cannot be written is not reported: onboarding comes again next time. */
        fun onTipsContinue() {
            if (busy || step.value !is OnboardingStep.Tips) return
            busy = true
            viewModelScope.launch {
                withContext(io) { completed.set(true) }
                flow.onOnboardingFinished()
            }
        }

        /** The first topic of Designs that the menu of the guide shows, with the content there is now. */
        private suspend fun firstDesignsTopic(): String? =
            (guide.state.first() as? GuideState.Content)
                ?.topics
                ?.firstOrNull { it.section == GuideSection.Designs }
                ?.id
    }
