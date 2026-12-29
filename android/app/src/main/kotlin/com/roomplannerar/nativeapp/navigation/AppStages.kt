package com.roomplannerar.nativeapp.navigation

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.roomplannerar.core.data.launch.PostLaunchTarget
import com.roomplannerar.core.ui.banner.rememberReduceMotion

private const val FADE_MILLIS = 200

/**
 * The parts of the app in the order of the launch: the launch screens (no [stage] yet), the consent request,
 * onboarding, the main screen. Each replaces the one before it, so "Back" never returns to it.
 */
@Composable
fun AppStages(
    stage: PostLaunchTarget?,
    launch: @Composable () -> Unit,
    consent: @Composable () -> Unit,
    onboarding: @Composable () -> Unit,
    home: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Crossfade(
        targetState = stage,
        modifier = modifier,
        animationSpec = if (rememberReduceMotion()) snap() else tween(FADE_MILLIS),
        label = "app-stage",
    ) { shown ->
        when (shown) {
            null -> launch()
            is PostLaunchTarget.Consent -> consent()
            PostLaunchTarget.Onboarding -> onboarding()
            PostLaunchTarget.Home -> home()
        }
    }
}
