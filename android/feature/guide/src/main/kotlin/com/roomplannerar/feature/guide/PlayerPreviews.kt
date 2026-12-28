package com.roomplannerar.feature.guide

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.roomplannerar.core.data.guide.GuideSection
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.collections.immutable.persistentListOf

internal val samplePlayer =
    PlayerUiState(
        section = GuideSection.Designs,
        topics =
            persistentListOf(
                TopicUi("first", "Placing your first model"),
                TopicUi("save", "Saving and restoring a design"),
                TopicUi("share", "Sharing a design"),
            ),
        current = 1,
        video = VideoUiState(hasFrame = true, playing = true, started = true, controlsShown = true),
    )

@Composable
private fun PlayerPreview(state: PlayerUiState) {
    RoomPlannerTheme { PlayerScreen(state, onAction = {}, video = {}) }
}

@Preview
@Composable
private fun PlayerStartingPreview() = PlayerPreview(samplePlayer.copy(video = VideoUiState()))

@Preview
@Composable
private fun PlayerPlayingPreview() = PlayerPreview(samplePlayer)

@Preview
@Composable
private fun PlayerPausedPreview() =
    PlayerPreview(
        samplePlayer.copy(video = VideoUiState(hasFrame = true, started = true)),
    )

@Preview
@Composable
private fun PlayerBufferingPreview() =
    PlayerPreview(
        samplePlayer.copy(video = samplePlayer.video.copy(buffering = true)),
    )

@Preview
@Composable
private fun PlayerLastTopicPreview() =
    PlayerPreview(
        samplePlayer.copy(current = 2, target = 2, video = VideoUiState(hasFrame = true, started = true, ended = true)),
    )

@Preview
@Composable
private fun PlayerOfflinePreview() =
    PlayerPreview(
        samplePlayer.copy(video = VideoUiState(failure = VideoFailure.Offline())),
    )

@Preview
@Composable
private fun PlayerErrorPreview() = PlayerPreview(samplePlayer.copy(video = VideoUiState(failure = VideoFailure.Error)))
