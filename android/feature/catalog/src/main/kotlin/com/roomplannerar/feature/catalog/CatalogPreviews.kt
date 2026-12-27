package com.roomplannerar.feature.catalog

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.collections.immutable.persistentListOf

internal val sampleRooms =
    persistentListOf(
        RoomUi("kitchen", "Kitchen", "poster-kitchen", "icon-kitchen", available = true),
        RoomUi("bedroom", "Bedroom", "poster-bedroom", "icon-bedroom", available = true),
        RoomUi("office", "Home office", "poster-office", "icon-office", available = false),
    )

internal val sampleCatalog =
    CatalogUiState.Content(
        rooms = sampleRooms,
        selectedRoomId = "kitchen",
        categories =
            persistentListOf(
                CategoryTileUi("chairs", "Chairs", "category-chairs", comingSoon = false),
                CategoryTileUi("tables", "Tables", "category-tables", comingSoon = false),
                CategoryTileUi("islands", "Kitchen islands and trolleys", "category-islands", comingSoon = true),
                CategoryTileUi("sofas", "Sofas", "category-sofas", comingSoon = false),
                CategoryTileUi("lights", "Lights", null, comingSoon = true),
            ),
    )

@Composable
private fun CatalogPreview(state: CatalogUiState) {
    RoomPlannerTheme { CatalogScreen(state, onAction = {}) }
}

@Preview
@Composable
private fun StartingPreview() = CatalogPreview(CatalogUiState.Starting)

@Preview
@Composable
private fun LoadingPreview() = CatalogPreview(CatalogUiState.Loading)

@Preview
@Composable
private fun OfflinePreview() = CatalogPreview(CatalogUiState.Offline())

@Preview
@Composable
private fun StillOfflinePreview() = CatalogPreview(CatalogUiState.Offline(stillOffline = true))

@Preview
@Composable
private fun ErrorPreview() = CatalogPreview(CatalogUiState.Error)

@Preview
@Composable
private fun EmptyPreview() = CatalogPreview(CatalogUiState.Empty)

@Preview
@Composable
private fun ContentPreview() = CatalogPreview(sampleCatalog)

@Preview
@Composable
private fun NoCategoriesPreview() = CatalogPreview(sampleCatalog.copy(categories = persistentListOf()))

@Preview(fontScale = 2f)
@Composable
private fun LargeFontPreview() = CatalogPreview(sampleCatalog)
