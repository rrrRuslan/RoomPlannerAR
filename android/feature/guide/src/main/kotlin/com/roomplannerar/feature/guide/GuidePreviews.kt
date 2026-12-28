package com.roomplannerar.feature.guide

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.roomplannerar.core.data.guide.GuideSection
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.collections.immutable.persistentListOf

internal val sampleGuide =
    GuideUiState.Content(
        persistentListOf(
            SectionUi(
                GuideSection.Designs,
                persistentListOf(
                    TopicUi("first", "Placing your first model"),
                    TopicUi("save", "Saving and restoring a design"),
                ),
            ),
            SectionUi(GuideSection.Scans, persistentListOf(TopicUi("corners", "Corner capture"))),
        ),
    )

internal val samplePlayer = PlayerUiState(GuideSection.Designs, "Saving and restoring a design", 2, 3)

@Composable
private fun GuidePreview(state: GuideUiState) {
    RoomPlannerTheme { GuideScreen(state, onAction = {}) }
}

@Preview
@Composable
private fun StartingPreview() = GuidePreview(GuideUiState.Starting)

@Preview
@Composable
private fun LoadingPreview() = GuidePreview(GuideUiState.Loading)

@Preview
@Composable
private fun OfflinePreview() = GuidePreview(GuideUiState.Offline())

@Preview
@Composable
private fun StillOfflinePreview() = GuidePreview(GuideUiState.Offline(stillOffline = true))

@Preview
@Composable
private fun ErrorPreview() = GuidePreview(GuideUiState.Error)

@Preview
@Composable
private fun EmptyPreview() = GuidePreview(GuideUiState.Empty())

@Preview
@Composable
private fun ContentPreview() = GuidePreview(sampleGuide)

@Preview
@Composable
private fun PlayerPreview() {
    RoomPlannerTheme { PlayerScreen(samplePlayer, onBack = {}) }
}
