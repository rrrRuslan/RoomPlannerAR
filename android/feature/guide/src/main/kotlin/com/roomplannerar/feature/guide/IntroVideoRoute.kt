package com.roomplannerar.feature.guide

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.roomplannerar.feature.guide.player.Media3VideoPlayer

/**
 * The intro video of onboarding: the player of the guide with the topic [topicId] alone. [onSkip] is the only way on,
 * [onBack] the system "Back", [onUnavailable] a topic that is no longer in the guide. The video stops on each.
 */
@Composable
fun IntroVideoRoute(
    topicId: String,
    onSkip: () -> Unit,
    onBack: () -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IntroVideoHost(topicId, onSkip, onBack, onUnavailable, modifier) { hiltViewModel() }
}

/**
 * [IntroVideoRoute] with the view model given by the caller: tests have no Hilt graph. A navigation of its own with
 * one destination gives the player its arguments, as in the guide.
 */
@Composable
internal fun IntroVideoHost(
    topicId: String,
    onSkip: () -> Unit,
    onBack: () -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier = Modifier,
    playerViewModel: @Composable (topicId: String) -> PlayerViewModel,
) {
    NavHost(
        navController = rememberNavController(),
        startDestination = PlayerDestination(topicId, singleTopic = true),
        modifier = modifier,
    ) {
        composable<PlayerDestination> { entry ->
            IntroVideoPlayer(
                viewModel = playerViewModel(entry.toRoute<PlayerDestination>().topicId),
                onSkip = onSkip,
                onBack = onBack,
                onUnavailable = onUnavailable,
            )
        }
    }
}

@Composable
private fun IntroVideoPlayer(
    viewModel: PlayerViewModel,
    onSkip: () -> Unit,
    onBack: () -> Unit,
    onUnavailable: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val gone by viewModel.gone.collectAsStateWithLifecycle()
    val unavailable by rememberUpdatedState(onUnavailable)
    LaunchedEffect(gone) { if (gone) unavailable() }
    playerEffects(viewModel)
    BackHandler {
        viewModel.stop()
        onBack()
    }
    val exo = (viewModel.player as? Media3VideoPlayer)?.exo
    IntroVideoScreen(
        uiState = state,
        onAction = viewModel::onAction,
        onSkip = {
            viewModel.stop()
            onSkip()
        },
        video = { modifier -> exo?.let { InlineVideo(it, modifier) } },
    )
}
