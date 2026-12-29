package com.roomplannerar.feature.guide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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

/** The name of the property is [TOPIC_ID_ARG]: the player reads it from its saved state. */
@Serializable
internal data class PlayerDestination(
    val topicId: String,
    /** The name of the property is [SINGLE_TOPIC_ARG]. */
    val singleTopic: Boolean = false,
)

@Serializable
internal data object PrivacyDestination

/** The screen behind the "Privacy" row: another module draws it, the app wires it in. */
typealias PrivacyContent =
    @Composable (
        onBack: () -> Unit,
        modifier: Modifier,
    ) -> Unit

/** The user guide: the menu, then the player of a section. [onClose] is "Back" from the menu. */
@Composable
fun GuideRoute(
    onClose: () -> Unit,
    privacy: PrivacyContent,
    modifier: Modifier = Modifier,
) {
    GuideHost(onClose = onClose, viewModel = hiltViewModel(), modifier = modifier, privacy = privacy) {
        hiltViewModel()
    }
}

/** The screens keep clear of the system bars themselves: the full-screen video covers them. */
@Composable
internal fun Modifier.guideInsets(): Modifier =
    windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))

/** [GuideRoute] with the view models given by the caller: tests have no Hilt graph. */
@Composable
internal fun GuideHost(
    onClose: () -> Unit,
    viewModel: GuideViewModel,
    modifier: Modifier = Modifier,
    privacy: PrivacyContent = { _, _ -> },
    playerViewModel: @Composable (topicId: String) -> PlayerViewModel,
) {
    val navController = rememberNavController()
    val reduceMotion = rememberReduceMotion()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val icons = remember(viewModel) { IconLoader(viewModel.icons.asIconSource()) }
    // The topic the player is on, and the one the menu has to give the focus of the screen reader back to.
    var lastTopic by rememberSaveable { mutableStateOf<String?>(null) }
    var returned by rememberSaveable { mutableStateOf<String?>(null) }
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
                LaunchedEffect(Unit) {
                    if (lastTopic != null) returned = lastTopic
                    lastTopic = null
                }
                BackHandler(onBack = onClose)
                GuideScreen(
                    uiState = state,
                    onAction = { action ->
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

                            GuideAction.OpenPrivacy -> {
                                if (navController.currentDestination?.hasRoute<MenuDestination>() == true) {
                                    lastTopic = PRIVACY_FOCUS
                                    navController.navigate(PrivacyDestination)
                                }
                            }

                            GuideAction.Retry -> {
                                viewModel.onAction(action)
                            }
                        }
                    },
                    modifier = Modifier.guideInsets(),
                    focusTopic = returned,
                    onFocused = { returned = null },
                )
            }
            composable<PrivacyDestination> {
                privacy({ navController.popBackStack(MenuDestination, inclusive = false) }, Modifier.guideInsets())
            }
            composable<PlayerDestination> { entry ->
                PlayerRoute(
                    viewModel = playerViewModel(entry.toRoute<PlayerDestination>().topicId),
                    onBack = { navController.popBackStack(MenuDestination, inclusive = false) },
                    onTopic = { lastTopic = it },
                )
            }
        }
    }
}
