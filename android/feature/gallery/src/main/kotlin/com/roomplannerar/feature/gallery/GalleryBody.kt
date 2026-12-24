package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.roomplannerar.core.ui.format.DeviceFormats
import kotlinx.collections.immutable.ImmutableSet

/** What is under the upper part: the items or the state that replaces them. */
@Composable
internal fun GalleryBody(
    uiState: GalleryUiState,
    tab: GalleryTab,
    formats: DeviceFormats,
    list: LazyListState,
    barPadding: PaddingValues,
    grid: Boolean,
    launching: Boolean,
    checkingAr: Boolean,
    selected: ImmutableSet<String>?,
    listModifier: Modifier,
    onAction: (GalleryAction) -> Unit,
) {
    val texts = tab.texts
    when (uiState) {
        GalleryUiState.Loading -> {
            GallerySkeleton(asGrid = grid)
        }

        is GalleryUiState.Empty -> {
            EmptyTab(texts, formats, Modifier.padding(barPadding))
        }

        is GalleryUiState.Content -> {
            if (uiState.matched == 0) {
                NoResults(tab.texts, uiState.itemCount, formats, barPadding)
                return
            }
            GalleryList(
                uiState,
                formats,
                list,
                barPadding,
                asGrid = grid,
                selection =
                    selected?.let { ids ->
                        CardSelection(ids) { onAction(SelectionAction.Toggle(it)) }
                    },
                modifier = listModifier,
                onOpen = { onAction(GalleryAction.Open) }.takeUnless { launching },
                // A design opens in AR; a scan opens as a plan of the room.
                checkingAr = checkingAr && tab == GalleryTab.Designs,
            )
        }

        GalleryUiState.Error -> {
            StorageError(texts, barPadding) { onAction(GalleryAction.Retry) }
        }
    }
}
