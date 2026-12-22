package com.roomplannerar.feature.launch

import androidx.compose.runtime.Immutable

/** What the launch screen shows. The next route is chosen by the ViewModel when the launch ends. */
@Immutable
sealed interface LaunchUiState {
    /** [firstLaunch]: the full animation, no skipping. */
    data class Splash(
        val firstLaunch: Boolean,
    ) : LaunchUiState

    data object Loading : LaunchUiState

    /** [retrying]: "Retry" was pressed while still offline; the button shows a spinner for a moment. */
    data class Offline(
        val retrying: Boolean = false,
    ) : LaunchUiState

    data object Error : LaunchUiState

    data object ForcedUpdate : LaunchUiState

    /** The soft update dialog over the screen that follows. */
    data object SoftUpdate : LaunchUiState

    /** The launch screens are done and the app navigates on; nothing is drawn. */
    data object Finished : LaunchUiState
}

sealed interface LaunchAction {
    data class SplashFinished(
        val fullyPlayed: Boolean,
    ) : LaunchAction

    data object Retry : LaunchAction

    data object Continue : LaunchAction

    data object Update : LaunchAction

    data object Later : LaunchAction
}

/** One-shot messages and navigation. */
sealed interface LaunchEvent {
    data object StillOffline : LaunchEvent

    data object StoreNotOpened : LaunchEvent

    data class Finished(
        val target: com.roomplannerar.core.data.launch.PostLaunchTarget,
    ) : LaunchEvent
}
