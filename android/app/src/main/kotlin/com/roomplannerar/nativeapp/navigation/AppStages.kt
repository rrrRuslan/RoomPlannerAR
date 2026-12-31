package com.roomplannerar.nativeapp.navigation

import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.roomplannerar.core.data.launch.PostLaunchTarget
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.onetime.SettledTouches

private const val FADE_MILLIS = 200

/**
 * The parts of the app in the order of the launch: the launch screens (no [stage] yet), the consent request,
 * onboarding, the main screen. Each replaces the one before it, so "Back" never returns to it.
 */
@OptIn(ExperimentalAnimationApi::class) // `Transition.Crossfade`: it tells when the fade is over.
@Composable
fun AppStages(
    stage: PostLaunchTarget?,
    launch: @Composable () -> Unit,
    consent: @Composable () -> Unit,
    onboarding: @Composable () -> Unit,
    home: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val transition = updateTransition(stage, label = "app-stage")
    transition.Crossfade(
        modifier = modifier,
        animationSpec = if (rememberReduceMotion()) snap() else tween(FADE_MILLIS),
    ) { shown ->
        if (shown == null) {
            launch()
        } else {
            // A double tap on the button that ends one stage must not press what the next one has there.
            SettledTouches(moving = transition.currentState != transition.targetState) {
                when (shown) {
                    is PostLaunchTarget.Consent -> consent()
                    PostLaunchTarget.Onboarding -> onboarding()
                    PostLaunchTarget.Home -> home()
                }
            }
        }
    }
}
