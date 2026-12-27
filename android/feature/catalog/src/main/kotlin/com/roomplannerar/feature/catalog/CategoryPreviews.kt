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

internal val sampleChips =
    persistentListOf(
        ChipUi("room", "Room", "kitchen", 1),
        ChipUi("color", "Color", null, 2),
    )

internal val sampleSheet =
    FilterSheetUi(
        types =
            persistentListOf(
                FilterTypeUi("room", "Room", 1),
                FilterTypeUi("material", "Material", 0),
                FilterTypeUi("color", "Color", 2),
            ),
        results = 12,
        canClear = true,
    )

internal val sampleRoomPage =
    sampleSheet.copy(
        type =
            FilterTypePageUi(
                id = "room",
                name = "Room",
                tintIcons = true,
                allSelected = false,
                tags =
                    persistentListOf(
                        FilterTagUi("kitchen", "kitchen", "icon-1", selected = true, locked = false),
                        FilterTagUi("bedroom", "bedroom", "icon-2", selected = false, locked = false),
                        FilterTagUi("office", "home office", "icon-3", selected = false, locked = true),
                    ),
            ),
    )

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

@Preview
@Composable
private fun ChipsPreview() = CategoryPreview(sampleCategory.copy(chips = sampleChips, canFilter = true))

@Preview
@Composable
private fun FilteredEmptyPreview() =
    CategoryPreview(sampleCategory.copy(models = persistentListOf(), chips = sampleChips, canFilter = true))

@Preview
@Composable
private fun UnavailablePreview() = CategoryPreview(CategoryUiState.Unavailable("Chairs"))

@Preview(showBackground = true)
@Composable
private fun FilterMainPreview() {
    RoomPlannerTheme { FilterSheetContent(sampleSheet, onAction = {}) }
}

@Preview(showBackground = true)
@Composable
private fun FilterTypePreview() {
    RoomPlannerTheme { FilterSheetContent(sampleRoomPage, onAction = {}) }
}
