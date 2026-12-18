package com.roomplannerar.feature.gallery

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList

@Immutable
data class GalleryItemUi(
    val id: String,
    val name: String,
)

sealed interface GalleryUiState {
    data object Loading : GalleryUiState

    /** No saved designs. */
    data object Empty : GalleryUiState

    data class Content(
        val items: ImmutableList<GalleryItemUi>,
    ) : GalleryUiState

    /** The local storage could not be read; the screen offers "Retry". */
    data object Error : GalleryUiState
}

sealed interface GalleryAction {
    data object Retry : GalleryAction
}
