package com.roomplannerar.feature.gallery

import androidx.compose.runtime.Immutable
import com.roomplannerar.core.data.gallery.DateGroup
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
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

enum class GalleryTab {
    Designs,
    Scans,
}

/** What the screen shows: the selected tab and the state of its items. */
data class GalleryPage(
    val tab: GalleryTab = GalleryTab.Designs,
    val content: GalleryUiState = GalleryUiState.Loading,
    /** Something is being opened: further taps must not open a second screen. */
    val launching: Boolean = false,
    /** AR support is not known yet: everything that enters AR shows that it is loading. */
    val checkingAr: Boolean = false,
    /** Grid instead of list; one choice for both tabs. */
    val grid: Boolean = false,
    /** The chosen items of selection mode; null outside of it. */
    val selected: ImmutableSet<String>? = null,
    val deletion: DeletionState = DeletionState(),
)

sealed interface GalleryUiState {
    data object Loading : GalleryUiState

    /**
     * The storage was read. [refreshFailure] is set when a later read failed: what is shown stays, with a message
     * and "Retry". Every failed read has its own number, so the message appears again.
     */
    sealed interface Loaded : GalleryUiState {
        val refreshFailure: Int?
    }

    /** Nothing is saved in the tab. */
    data class Empty(
        override val refreshFailure: Int? = null,
    ) : Loaded

    data class Content(
        val sections: ImmutableList<GallerySectionUi>,
        val itemCount: Int,
        override val refreshFailure: Int? = null,
        /** How many of [itemCount] match the search; null without a query. Zero leaves [sections] empty. */
        val matched: Int? = null,
    ) : Loaded

    /** Storage could not be read and there is nothing to show yet; the screen offers "Retry". */
    data object Error : GalleryUiState
}

sealed interface GalleryAction {
    data class SelectTab(
        val tab: GalleryTab,
    ) : GalleryAction

    data object Retry : GalleryAction

    /** "View as Grid" or "View as List". */
    data object ToggleView : GalleryAction

    /** The text of the search field changed. */
    data class SetQuery(
        val query: String,
    ) : GalleryAction

    /** A card or an item of the "+" menu was chosen. */
    data object Open : GalleryAction

    /** The guide button: it opens a screen, but nothing starts in AR. */
    data object OpenGuide : GalleryAction

    /** The screen became visible: the storage is read again, and dates are grouped by the current day. */
    data object ScreenShown : GalleryAction

    /** The message about a failed refresh was swiped away. */
    data object RefreshErrorDismissed : GalleryAction
}

sealed interface SelectionAction : GalleryAction {
    /** "Select Items". */
    data object Start : SelectionAction

    /** "Done" or "Back": the choice is dropped. */
    data object End : SelectionAction

    data class Toggle(
        val id: String,
    ) : SelectionAction
}

sealed interface DeletionAction : GalleryAction {
    /** "Delete" or "Delete All": opens the dialog. */
    data object Request : DeletionAction

    /** "Cancel", "Back" or a tap outside the dialog. */
    data object Dismiss : DeletionAction

    data object Confirm : DeletionAction

    /** The message about items that could not be deleted is gone. */
    data object FailureShown : DeletionAction

    /** The counter was given the focus after a deletion. */
    data object CounterFocused : DeletionAction
}
