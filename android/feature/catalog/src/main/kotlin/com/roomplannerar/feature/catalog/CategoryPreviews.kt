package com.roomplannerar.feature.catalog

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.roomplannerar.core.data.catalog.DownloadFailure
import com.roomplannerar.core.data.catalog.ModelCardState
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

/** One model in every state of catalog.md, section 4. */
internal val sampleCategory =
    CategoryUiState.Content(
        title = "Chairs",
        models =
            persistentListOf(
                ModelUi("none", "Oslo chair", "preview-1"),
                ModelUi("downloading", "Bergen chair", "preview-2"),
                ModelUi("verifying", "Tromso chair", "preview-3"),
                ModelUi("failed", "Alta armchair with a very long name", "preview-4"),
                ModelUi("downloaded", "Narvik chair", "preview-5"),
                ModelUi("broken", "Vik chair", null),
            ),
    )

internal val sampleCards =
    persistentMapOf(
        "none" to ModelCardState.NotDownloaded,
        "downloading" to ModelCardState.Downloading(PREVIEW_PERCENT),
        "verifying" to ModelCardState.Downloading(null),
        "failed" to ModelCardState.Failed(DownloadFailure.Server),
        "downloaded" to ModelCardState.Downloaded,
        "broken" to ModelCardState.NotDownloaded,
    )

private const val PREVIEW_PERCENT = 40

@Composable
private fun CategoryPreview(state: CategoryUiState) {
    RoomPlannerTheme { CategoryScreen(state, cards = { sampleCards }, onAction = {}) }
}

@Preview
@Composable
private fun LoadingPreview() = CategoryPreview(CategoryUiState.Loading)

@Preview
@Composable
private fun OfflinePreview() = CategoryPreview(CategoryUiState.Offline())

@Preview
@Composable
private fun ErrorPreview() = CategoryPreview(CategoryUiState.Error)

@Preview
@Composable
private fun CardsPreview() = CategoryPreview(sampleCategory)

@Preview(fontScale = 2f)
@Composable
private fun LargeFontPreview() = CategoryPreview(sampleCategory)
