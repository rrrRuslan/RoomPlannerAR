package com.roomplannerar.feature.guide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import kotlinx.serialization.Serializable

@Serializable
internal data object MenuDestination

@Serializable
internal data class PlayerDestination(
    val topicId: String,
)

/** The user guide: the menu, then the player of a section. [onClose] is "Back" from the menu. */
@Composable
fun GuideRoute(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GuideHost(onClose = onClose, viewModel = hiltViewModel(), modifier = modifier)
}

/** [GuideRoute] with the view model given by the caller: tests have no Hilt graph. */
@Composable
internal fun GuideHost(
    onClose: () -> Unit,
    viewModel: GuideViewModel,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val reduceMotion = rememberReduceMotion()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val icons = remember(viewModel) { IconLoader(viewModel.icons.asIconSource()) }
    CompositionLocalProvider(LocalIconLoader provides icons) {
        NavHost(
            navController = navController,
            startDestination = MenuDestination,
            modifier = modifier,
            enterTransition = { if (reduceMotion) EnterTransition.None else fadeIn() },
            exitTransition = { if (reduceMotion) ExitTransition.None else fadeOut() },
        ) {
            composable<MenuDestination> {
                LifecycleResumeEffect(viewModel) {
                    viewModel.onShown()
                    onPauseOrDispose {}
                }
                BackHandler(onBack = onClose)
                GuideScreen(state, onAction = { action ->
                    when (action) {
                        GuideAction.Back -> {
                            onClose()
                        }

                        is GuideAction.OpenTopic -> {
                            // A second tap during the transition opens nothing more.
                            if (navController.currentDestination?.hasRoute<MenuDestination>() == true) {
                                navController.navigate(PlayerDestination(action.topicId))
                            }
                        }

                        GuideAction.Retry -> {
                            viewModel.onAction(action)
                        }
                    }
                })
            }
            composable<PlayerDestination> { entry ->
                val topicId = entry.toRoute<PlayerDestination>().topicId
                val back: () -> Unit = { navController.popBackStack(MenuDestination, inclusive = false) }
                // The open player keeps the topics it was opened with: new content changes the menu only.
                var page by remember { mutableStateOf(state.playerAt(topicId)) }
                LaunchedEffect(state) {
                    if (page == null) {
                        page = state.playerAt(topicId)
                        // Restored after the process died, and the topic is not to be had.
                        if (page == null && state.isSettled) back()
                    }
                }
                when (val shown = page) {
                    // Never a bare screen: "Back" is there while the topics are read.
                    null -> GuideScaffold(stringResource(R.string.guide_title), back) {}

                    else -> PlayerScreen(shown, onBack = back)
                }
            }
        }
    }
}
