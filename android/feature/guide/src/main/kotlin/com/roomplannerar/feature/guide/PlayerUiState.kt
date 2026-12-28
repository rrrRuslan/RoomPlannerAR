package com.roomplannerar.feature.guide

import androidx.compose.runtime.Immutable
import com.roomplannerar.core.data.guide.GuideSection
import kotlinx.collections.immutable.ImmutableList

/** The player of one section (`docs/design/screens/user-guide.md`, sections 3 to 5). */
@Immutable
data class PlayerUiState(
    val section: GuideSection,
    val topics: ImmutableList<TopicUi>,
    /** The topic whose video is loaded. */
    val current: Int,
    /** The topic the pages should turn to: another one than [current] after the video has ended. */
    val target: Int = current,
    val video: VideoUiState = VideoUiState(),
    val fullScreen: Boolean = false,
) {
    val topic: TopicUi get() = topics[current]
    val isFirst: Boolean get() = current == 0
    val isLast: Boolean get() = current == topics.lastIndex
}

/** The window of the video. */
@Immutable
data class VideoUiState(
    val hasFrame: Boolean = false,
    val buffering: Boolean = false,
    /** Playing, or about to once the data is there. */
    val playing: Boolean = false,
    /** False during the 2 s before the video starts by itself. */
    val started: Boolean = false,
    val ended: Boolean = false,
    /** The next topic follows in a moment. */
    val advancing: Boolean = false,
    val failure: VideoFailure? = null,
    /** Shown by a tap or an action; they hide again while the video plays. */
    val controlsShown: Boolean = false,
    /** A screen reader, a switch or a keyboard is in use: the controls never hide. */
    val keepControls: Boolean = false,
) {
    val spinner: Boolean get() = failure == null && !ended && (!hasFrame || buffering)

    val controlsVisible: Boolean
        get() {
            val stopped = (started && !playing && !ended) || (ended && !advancing)
            return failure == null && (keepControls || controlsShown || stopped)
        }
}

@Immutable
sealed interface VideoFailure {
    data class Offline(
        val stillOffline: Boolean = false,
    ) : VideoFailure

    data object Error : VideoFailure
}

sealed interface PlayerAction {
    data object Back : PlayerAction

    /** The pages have come to rest on this topic. */
    data class Settled(
        val page: Int,
    ) : PlayerAction

    /** A tap on the video itself, not on a button. */
    data object Tap : PlayerAction

    /** "Play", "Pause" or "Play again", also the activation of the video by a screen reader. */
    data object TogglePlayback : PlayerAction

    data object FullScreen : PlayerAction

    data object ExitFullScreen : PlayerAction

    data object Retry : PlayerAction
}
