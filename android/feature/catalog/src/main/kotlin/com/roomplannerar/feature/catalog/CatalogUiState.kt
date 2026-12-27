package com.roomplannerar.feature.catalog

import androidx.compose.runtime.Immutable
import com.roomplannerar.core.data.catalog.CatalogState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** The "Catalog" screen: rooms and the categories of the selected one (docs/design/screens/catalog.md, 2 and 6). */
sealed interface CatalogUiState {
    /** The first state of the data is not there yet (a frame or two): only the bar is drawn. */
    data object Starting : CatalogUiState

    data object Loading : CatalogUiState

    data class Offline(
        /** "Retry" was pressed without a connection. */
        val stillOffline: Boolean = false,
    ) : CatalogUiState

    data object Error : CatalogUiState

    data object Empty : CatalogUiState

    @Immutable
    data class Content(
        val rooms: ImmutableList<RoomUi>,
        val selectedRoomId: String,
        val categories: ImmutableList<CategoryTileUi>,
    ) : CatalogUiState
}

@Immutable
data class RoomUi(
    val id: String,
    val name: String,
    val posterUrl: String?,
    val iconUrl: String?,
    val available: Boolean,
)

@Immutable
data class CategoryTileUi(
    val id: String,
    val name: String,
    val posterUrl: String?,
    val comingSoon: Boolean,
)

sealed interface CatalogAction {
    data class SelectRoom(
        val roomId: String,
    ) : CatalogAction

    data class OpenCategory(
        val categoryId: String,
    ) : CatalogAction

    data object Retry : CatalogAction

    data object Back : CatalogAction
}

internal fun CatalogState.toUiState(stillOffline: Boolean): CatalogUiState =
    when (this) {
        CatalogState.Loading -> {
            CatalogUiState.Loading
        }

        CatalogState.Offline -> {
            CatalogUiState.Offline(stillOffline)
        }

        CatalogState.Error -> {
            CatalogUiState.Error
        }

        CatalogState.Empty -> {
            CatalogUiState.Empty
        }

        is CatalogState.Content -> {
            CatalogUiState.Content(
                rooms =
                    catalog.rooms
                        .map { RoomUi(it.id, it.name, it.posterUrl, it.iconUrl, it.available) }
                        .toImmutableList(),
                selectedRoomId = selectedRoom.id,
                categories =
                    selectedRoom.categories
                        .map { CategoryTileUi(it.id, it.name, it.posterUrl, it.comingSoon) }
                        .toImmutableList(),
            )
        }
    }
