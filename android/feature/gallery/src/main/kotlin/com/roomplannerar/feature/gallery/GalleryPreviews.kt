package com.roomplannerar.feature.gallery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import com.roomplannerar.core.data.gallery.DateGroup
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.ui.format.rememberDeviceFormats
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import java.time.Instant

internal val previewContent =
    GalleryUiState.Content(
        sections =
            persistentListOf(
                GallerySectionUi(
                    DateGroup.Previous7Days,
                    persistentListOf(GalleryItemUi("1", "Living room", Instant.parse("2026-12-12T15:05:00Z"))),
                ),
            ),
        itemCount = 1,
    )

@Composable
private fun PreviewScreen(uiState: GalleryUiState) {
    RoomPlannerTheme { GalleryScreen(uiState, onAction = {}) }
}

@Preview(showBackground = true, name = "Loading")
@Composable
private fun GalleryLoadingPreview() = PreviewScreen(GalleryUiState.Loading)

@Preview(showBackground = true, name = "Empty")
@Composable
private fun GalleryEmptyPreview() = PreviewScreen(GalleryUiState.Empty())

@Preview(showBackground = true, name = "Content")
@Composable
private fun GalleryContentPreview() = PreviewScreen(previewContent)

@Preview(showBackground = true, name = "Content, refresh failed")
@Composable
private fun GalleryRefreshFailedPreview() = PreviewScreen(previewContent.copy(refreshFailure = 1))

@Preview(showBackground = true, name = "Search, no results")
@Composable
private fun GalleryNoResultsPreview() = PreviewScreen(previewContent.copy(sections = persistentListOf(), matched = 0))

@Preview(showBackground = true, name = "Selection mode")
@Composable
private fun GallerySelectionPreview() {
    RoomPlannerTheme { GalleryScreen(previewContent, onAction = {}, selected = persistentSetOf("1")) }
}

@Preview(showBackground = true, name = "Error")
@Composable
private fun GalleryErrorPreview() = PreviewScreen(GalleryUiState.Error)

@Preview(showBackground = true, name = "Scans, empty")
@Composable
private fun GalleryScansPreview() {
    RoomPlannerTheme { GalleryScreen(GalleryUiState.Empty(), onAction = {}, tab = GalleryTab.Scans) }
}

@Preview(showBackground = true, name = "Delete dialog")
@Composable
private fun GalleryDeleteDialogPreview() {
    RoomPlannerTheme {
        val confirmation = DeleteConfirmation(persistentSetOf("1", "2"), DeleteScope.Selected, GalleryTab.Designs)
        GalleryDeleteDialogContent(confirmation, rememberDeviceFormats(), onDismiss = {}, onConfirm = {})
    }
}
