package com.roomplannerar.core.data.launch

import com.roomplannerar.core.network.launch.LaunchPart

/** What the launch shows now (design.md, section 2.2). */
sealed interface LaunchStep {
    data object Splash : LaunchStep

    data object Loading : LaunchStep

    data object Offline : LaunchStep

    data object Error : LaunchStep

    data object ForcedUpdate : LaunchStep

    data class SoftUpdate(
        val recommended: AppVersion,
    ) : LaunchStep

    /** Launch screens are done: continue to the route chosen by [PostLaunchRouter]. */
    data object Proceed : LaunchStep
}

class LaunchInputs(
    val splashDone: Boolean,
    val attemptActive: Boolean,
    val snapshot: LaunchSnapshot?,
    /** The user pressed "Continue" on the error or offline screen. */
    val continued: Boolean,
    /** The soft dialog was answered, or must not be shown (a lifted forced update, A11). */
    val softHandled: Boolean,
    val installed: AppVersion?,
    val later: LaterRecord?,
    val nowMillis: Long,
)

object LaunchSteps {
    fun resolve(input: LaunchInputs): LaunchStep {
        val snapshot = input.snapshot
        return when {
            !input.splashDone -> {
                LaunchStep.Splash
            }

            snapshot == null -> {
                LaunchStep.Loading
            }

            // A later attempt (Retry, automatic retry, background refresh) shows the spinner only over the error and
            // offline screens. A blocking update from the cache stays until a new snapshot replaces it, and after
            // "Continue" there is no spinner either.
            input.attemptActive && !snapshot.catalogAvailable && !input.continued -> {
                LaunchStep.Loading
            }

            !snapshot.catalogAvailable && !input.continued -> {
                if (snapshot.isServerErrorWithoutCatalog) LaunchStep.Error else LaunchStep.Offline
            }

            else -> {
                versionStep(input, snapshot)
            }
        }
    }

    private fun versionStep(
        input: LaunchInputs,
        snapshot: LaunchSnapshot,
    ): LaunchStep {
        val policy = snapshot.clientConfig?.let { ClientPolicy.fromClientConfig(it) }
        val decision =
            UpdateDecider.decide(
                policy,
                input.installed,
                configFresh = snapshot.isFresh(LaunchPart.ClientConfig),
                duringLaunch = true,
                later = input.later,
                nowMillis = input.nowMillis,
            )
        return when {
            decision is UpdateDecision.Forced -> LaunchStep.ForcedUpdate
            decision is UpdateDecision.Soft && !input.softHandled -> LaunchStep.SoftUpdate(decision.recommended)
            else -> LaunchStep.Proceed
        }
    }
}
