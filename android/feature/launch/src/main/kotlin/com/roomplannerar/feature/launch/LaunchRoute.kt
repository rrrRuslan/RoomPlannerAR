package com.roomplannerar.feature.launch

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roomplannerar.core.data.launch.PostLaunchTarget
import com.roomplannerar.core.designsystem.theme.AppTheme

/** Entry of the launch flow. [onFinished] navigates on; the launch screens leave the composition afterwards. */
@Composable
fun LaunchRoute(
    onFinished: (PostLaunchTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: LaunchViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val stillOffline = stringResource(R.string.launch_still_offline)
    val storeNotOpened = stringResource(R.string.launch_store_not_opened)
    val currentOnFinished by rememberUpdatedState(onFinished)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                LaunchEvent.StillOffline -> {
                    snackbar.showSnackbar(stillOffline, duration = SnackbarDuration.Short)
                }

                LaunchEvent.StoreNotOpened -> {
                    snackbar.showSnackbar(storeNotOpened, duration = SnackbarDuration.Short)
                }

                is LaunchEvent.Finished -> {
                    currentOnFinished(event.target)
                    // After the callback: this completion removes the launch screens from the composition.
                    viewModel.onFinishHandled()
                }
            }
        }
    }
    LaunchScreen(state, viewModel::onAction, snackbar, modifier)
}

/** Stateless: one screen per [LaunchUiState]. */
@Composable
fun LaunchScreen(
    state: LaunchUiState,
    onAction: (LaunchAction) -> Unit,
    snackbar: SnackbarHostState,
    modifier: Modifier = Modifier,
    onMinimise: () -> Unit = rememberMinimiseApp(),
) {
    // Back minimises the app on loading, error and offline; it never skips or cancels anything (spec "Android back").
    val minimise = state is LaunchUiState.Loading || state is LaunchUiState.Error || state is LaunchUiState.Offline
    BackHandler(enabled = minimise, onBack = onMinimise)
    // The blocking screen cannot be closed with Back either.
    BackHandler(enabled = state is LaunchUiState.ForcedUpdate) { }
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (state) {
            is LaunchUiState.Splash -> {
                SplashScreen(state.firstLaunch, onFinished = { onAction(LaunchAction.SplashFinished(it)) })
            }

            LaunchUiState.Loading -> {
                LaunchLoadingScreen()
            }

            is LaunchUiState.Offline -> {
                LaunchOfflineScreen(
                    onRetry = { onAction(LaunchAction.Retry) },
                    onContinue = { onAction(LaunchAction.Continue) },
                    retrying = state.retrying,
                )
            }

            LaunchUiState.Error -> {
                LaunchErrorScreen({ onAction(LaunchAction.Retry) }, { onAction(LaunchAction.Continue) })
            }

            LaunchUiState.ForcedUpdate -> {
                ForcedUpdateScreen({ onAction(LaunchAction.Update) })
            }

            LaunchUiState.SoftUpdate -> {
                SoftUpdateDialog(
                    onUpdate = { onAction(LaunchAction.Update) },
                    onLater = { onAction(LaunchAction.Later) },
                    snackbar = { LaunchSnackbarHost(snackbar) },
                )
            }

            LaunchUiState.Finished -> {
                // Nothing is drawn: the app navigates on.
            }
        }
        if (state !is LaunchUiState.SoftUpdate) {
            LaunchSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** Moves the whole task to the background, like the home button. */
@Composable
private fun rememberMinimiseApp(): () -> Unit {
    val activity = LocalActivity.current
    return { activity?.moveTaskToBack(true) }
}

@Composable
fun LaunchSnackbarHost(
    state: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(
        state,
        modifier.windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
        ),
    ) { data ->
        Snackbar(
            data,
            shape = MaterialTheme.shapes.medium,
            containerColor = AppTheme.extraColors.surfaceElevated,
            contentColor = MaterialTheme.colorScheme.onSurface,
        )
    }
}
