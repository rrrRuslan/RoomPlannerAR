package com.roomplannerar.feature.gallery

import androidx.compose.runtime.Immutable
import com.roomplannerar.core.data.gallery.DateGroup
import kotlinx.collections.immutable.ImmutableList
import java.time.Instant

@Immutable
data class GalleryItemUi(
    val id: String,
    val name: String,
    val savedAt: Instant,
    val previewPath: String? = null,
)

@Immutable
data class GallerySectionUi(
    val group: DateGroup,
    val items: ImmutableList<GalleryItemUi>,
)

sealed interface GalleryUiState {
    data object Loading : GalleryUiState

    /** No saved designs. */
    data object Empty : GalleryUiState

    /** [refreshFailed]: the last refresh failed; the content stays and a retry message is shown above it. */
    data class Content(
        val sections: ImmutableList<GallerySectionUi>,
        val itemCount: Int,
        val refreshFailed: Boolean = false,
    ) : GalleryUiState

    /** Storage could not be read and there is nothing to show yet; the screen offers "Retry". */
    data object Error : GalleryUiState
}

sealed interface GalleryAction {
    data object Retry : GalleryAction

    /** The screen became visible: the storage is read again, and dates are grouped by the current day. */
    data object ScreenShown : GalleryAction
}
