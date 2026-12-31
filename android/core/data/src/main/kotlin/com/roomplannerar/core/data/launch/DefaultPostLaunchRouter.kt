package com.roomplannerar.core.data.launch

import com.roomplannerar.core.data.consent.ConsentDecision
import com.roomplannerar.core.data.consent.ConsentRepository
import com.roomplannerar.core.data.flags.LocalFlag
import com.roomplannerar.core.data.onboarding.OnboardingCompleted
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * `app-launch`, "Launch routing": consent while there is no saved decision, then onboarding until it is completed,
 * otherwise the main screen.
 */
class DefaultPostLaunchRouter
    @Inject
    constructor(
        private val consent: ConsentRepository,
        @OnboardingCompleted private val onboardingCompleted: LocalFlag,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) : PostLaunchRouter {
        override suspend fun route(): PostLaunchTarget =
            withContext(io) {
                val next = if (onboardingCompleted.isSet()) PostLaunchTarget.Home else PostLaunchTarget.Onboarding
                if (consent.current().decision == ConsentDecision.Unanswered) PostLaunchTarget.Consent(next) else next
            }
    }
