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

    /** [refreshFailed]: the last refresh failed; the content stays and a retry message is shown above it. */
    data class Content(
        val items: ImmutableList<GalleryItemUi>,
        val refreshFailed: Boolean = false,
    ) : GalleryUiState

    /** Storage could not be read and there is nothing to show yet; the screen offers "Retry". */
    data object Error : GalleryUiState
}

sealed interface GalleryAction {
    data object Retry : GalleryAction

    /** The screen became visible: the storage is read again. */
    data object ScreenShown : GalleryAction
}
