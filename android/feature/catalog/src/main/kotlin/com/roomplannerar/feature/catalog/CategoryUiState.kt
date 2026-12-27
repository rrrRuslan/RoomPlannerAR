package com.roomplannerar.feature.catalog

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** The screen of one category, also used to replace a placed model. */
sealed interface CategoryUiState {
    data object Starting : CategoryUiState

    data object Loading : CategoryUiState

    /** Replacement only: a category opened from "Catalog" goes back there instead. */
    data class Offline(
        val stillOffline: Boolean = false,
    ) : CategoryUiState

    /** Replacement only, like [Offline]. */
    data object Error : CategoryUiState

    /** Replacement: the category is gone, or nothing in it can take the place of the model. */
    data class Unavailable(
        /** The name of the category, when the data still has it. */
        val title: String? = null,
    ) : CategoryUiState

    /** The open category is gone or "Coming soon" now: the screen returns to "Catalog". */
    data object Gone : CategoryUiState

    @Immutable
    data class Content(
        val title: String,
        /** What passes the filter. */
        val models: ImmutableList<ModelUi>,
        /** Applied tags by type. */
        val chips: ImmutableList<ChipUi> = persistentListOf(),
        /** False: there is no tag to filter by. */
        val canFilter: Boolean = false,
        val sheet: FilterSheetUi? = null,
    ) : CategoryUiState
}

@Immutable
data class ModelUi(
    val id: String,
    val name: String,
    val previewUrl: String?,
)

/** The applied tags of one type: [value] is the name of the only tag, null when [count] of them are applied. */
@Immutable
data class ChipUi(
    val typeId: String,
    val typeName: String,
    val value: String?,
    val count: Int,
)

/** The filter sheet: [type] is null on the main page. */
@Immutable
data class FilterSheetUi(
    val types: ImmutableList<FilterTypeUi>,
    /** The number of "Show (N)". */
    val results: Int,
    val canClear: Boolean,
    val type: FilterTypePageUi? = null,
)

@Immutable
data class FilterTypeUi(
    val id: String,
    val name: String,
    val selected: Int,
)

@Immutable
data class FilterTypePageUi(
    val id: String,
    val name: String,
    /** Room icons are white and take the text colour; material and colour icons keep their own. */
    val tintIcons: Boolean,
    val allSelected: Boolean,
    val tags: ImmutableList<FilterTagUi>,
)

@Immutable
data class FilterTagUi(
    val id: String,
    val name: String,
    val iconUrl: String?,
    val selected: Boolean,
    val locked: Boolean,
)

sealed interface CategoryAction {
    data class SelectModel(
        val modelId: String,
    ) : CategoryAction

    data class RemoveChip(
        val typeId: String,
    ) : CategoryAction

    /** "Clear All" of the empty filtered grid. */
    data object ClearApplied : CategoryAction

    data object OpenFilter : CategoryAction

    /** "Back" of the main page, the scrim, a swipe or the system "Back". */
    data object CloseFilter : CategoryAction

    data object ShowResults : CategoryAction

    data object ClearDraft : CategoryAction

    data class OpenType(
        val typeId: String,
    ) : CategoryAction

    data class ToggleTag(
        val tagId: String,
    ) : CategoryAction

    data object ToggleAll : CategoryAction

    data object SaveType : CategoryAction

    data object DiscardType : CategoryAction

    data object Retry : CategoryAction

    data object Back : CategoryAction
}

/** What is said once: a snackbar, or for the screen reader only. */
sealed interface CategoryMessage {
    data object OfflineDownload : CategoryMessage

    data object NoSpace : CategoryMessage

    data class DownloadFailed(
        val name: String,
    ) : CategoryMessage

    data class ResultsShown(
        val count: Int,
    ) : CategoryMessage
}
