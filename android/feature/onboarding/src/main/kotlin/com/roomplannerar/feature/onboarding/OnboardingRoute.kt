package com.roomplannerar.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.roomplannerar.core.data.launch.OnboardingStep
import com.roomplannerar.core.ui.MinimiseOnBack
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import com.roomplannerar.core.ui.onetime.SettledTouches
import kotlinx.serialization.Serializable

private const val FADE_MILLIS = 200

@Serializable
internal data object IntroDestination

@Serializable
internal data class VideoDestination(
    val topicId: String,
)

@Serializable
internal data object TipsDestination

/** The video of a topic in onboarding: the player of the guide. "Back" returns to the intro. */
typealias IntroVideo =
    @Composable (
        topicId: String,
        onSkip: () -> Unit,
        onBack: () -> Unit,
        onUnavailable: () -> Unit,
    ) -> Unit

/** The first-launch onboarding (`add-onboarding`). It ends by changing what the app shows. */
@Composable
fun OnboardingRoute(
    video: IntroVideo,
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val step by viewModel.step.collectAsStateWithLifecycle()
    // Nothing of the navigation is saved: after the process dies onboarding starts from the intro.
    CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
        OnboardingSteps(step, viewModel, video, modifier)
    }
}

/**
 * One destination per step, so that the step has view models of its own and they go with it. The back stack holds
 * only the current step: where "Back" leads is decided by the view model.
 */
@Composable
private fun OnboardingSteps(
    step: OnboardingStep,
    viewModel: OnboardingViewModel,
    video: IntroVideo,
    modifier: Modifier,
) {
    val navController = rememberNavController()
    val start = remember { step.destination() }
    val reduceMotion = rememberReduceMotion()
    NavHost(
        navController = navController,
        startDestination = start,
        modifier = modifier,
        enterTransition = { if (reduceMotion) EnterTransition.None else fadeIn(tween(FADE_MILLIS)) },
        exitTransition = { if (reduceMotion) ExitTransition.None else fadeOut(tween(FADE_MILLIS)) },
    ) {
        composable<IntroDestination> {
            MinimiseOnBack()
            StepTouches { IntroScreen(onContinue = viewModel::onIntroContinue) }
        }
        composable<VideoDestination> { entry ->
            val topicId = entry.toRoute<VideoDestination>().topicId
            StepTouches {
                video(topicId, viewModel::onSkipVideo, viewModel::onVideoBack, viewModel::onVideoUnavailable)
            }
        }
        composable<TipsDestination> {
            BackHandler(onBack = viewModel::onTipsBack)
            StepTouches { TipsScreen(onContinue = viewModel::onTipsContinue) }
        }
    }
    LaunchedEffect(step) {
        val destination = step.destination()
        val shown = navController.currentDestination ?: return@LaunchedEffect
        if (!shown.hasRoute(destination::class)) {
            navController.navigate(destination) { popUpTo(navController.graph.id) }
        }
    }
}

/** A step takes touches once its destination has settled: the next step has its button where this one had it. */
@Composable
private fun StepTouches(content: @Composable () -> Unit) {
    // The entry of a destination is resumed when its transition is over.
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    SettledTouches(moving = !lifecycle.isAtLeast(Lifecycle.State.RESUMED), content = content)
}

private fun OnboardingStep.destination(): Any =
    when (this) {
        OnboardingStep.Intro -> IntroDestination
        is OnboardingStep.Video -> VideoDestination(topicId)
        is OnboardingStep.Tips -> TipsDestination
    }
