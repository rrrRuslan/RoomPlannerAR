package com.roomplannerar.feature.gallery

import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Selection mode: null while it is off. */
internal class GallerySelection {
    private val mutableIds = MutableStateFlow<Set<String>?>(null)
    val ids: StateFlow<Set<String>?> = mutableIds.asStateFlow()

    fun onAction(action: SelectionAction) {
        when (action) {
            SelectionAction.Start -> {
                mutableIds.value = emptySet()
            }

            SelectionAction.End -> {
                mutableIds.value = null
            }

            is SelectionAction.Toggle -> {
                mutableIds.update { ids -> ids?.let { if (action.id in it) it - action.id else it + action.id } }
            }
        }
    }
}

/**
 * The selected items among those [content] shows: only they can be deleted. Null (no selection mode) when there is
 * nothing to choose from.
 */
internal fun Set<String>?.shownIn(content: GalleryUiState): ImmutableSet<String>? {
    val sections = (content as? GalleryUiState.Content)?.sections.orEmpty()
    if (this == null || sections.isEmpty()) return null
    return sections
        .flatMap { it.items }
        .map { it.id }
        .filter { it in this }
        .toImmutableSet()
}
