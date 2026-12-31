package com.roomplannerar.feature.guide

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.collections.immutable.persistentListOf

private val sampleIntroVideo =
    samplePlayer.copy(topics = persistentListOf(TopicUi("first", "Placing your first model")), current = 0, target = 0)

@Composable
private fun IntroVideoPreview(video: VideoUiState) {
    RoomPlannerTheme { IntroVideoScreen(sampleIntroVideo.copy(video = video), {}, {}, video = {}) }
}

@Preview
@Composable
private fun IntroVideoLoadingPreview() = IntroVideoPreview(VideoUiState())

@Preview
@Composable
private fun IntroVideoFirstFramePreview() = IntroVideoPreview(VideoUiState(hasFrame = true))

@Preview
@Composable
private fun IntroVideoPlayingPreview() = IntroVideoPreview(samplePlayer.video)

@Preview
@Composable
private fun IntroVideoPausedPreview() = IntroVideoPreview(VideoUiState(hasFrame = true, started = true))

@Preview
@Composable
private fun IntroVideoBufferingPreview() = IntroVideoPreview(samplePlayer.video.copy(buffering = true))

@Preview
@Composable
private fun IntroVideoEndedPreview() = IntroVideoPreview(VideoUiState(hasFrame = true, started = true, ended = true))

@Preview
@Composable
private fun IntroVideoOfflinePreview() = IntroVideoPreview(VideoUiState(failure = VideoFailure.Offline()))

@Preview
@Composable
private fun IntroVideoErrorPreview() = IntroVideoPreview(VideoUiState(failure = VideoFailure.Error))
