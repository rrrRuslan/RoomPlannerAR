package com.roomplannerar.feature.gallery

import com.roomplannerar.core.data.gallery.groupByDate
import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.data.repository.GalleryRepository
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import java.time.Clock
import javax.inject.Provider

/** Reads the items of one tab: every tab has its own content, error and refresh message. */
internal class GalleryTabReader(
    private val kind: GalleryItemKind,
    private val repository: GalleryRepository,
    private val clock: Provider<Clock>,
) {
    private val attempt = MutableStateFlow(0)
    private val dismissedFailure = MutableStateFlow(0)

    /** What the last successful read showed; it stays on screen when a later refresh fails. */
    private var lastLoaded: GalleryUiState.Loaded? = null
    private var failures = 0
    private var current: GalleryUiState = GalleryUiState.Loading

    private val storage =
        attempt.flatMapLatest {
            repository
                .observeItems(kind)
                .map<List<GalleryItem>, GalleryUiState> { items -> items.toUiState().also { lastLoaded = it } }
                .catch { emit(lastLoaded?.failed(++failures) ?: GalleryUiState.Error) }
                .onStart { if (lastLoaded == null) emit(GalleryUiState.Loading) }
        }

    val state: Flow<GalleryUiState> =
        combine(storage, dismissedFailure) { state, dismissed ->
            val loaded = state as? GalleryUiState.Loaded
            if (loaded?.refreshFailure == dismissed) loaded.failed(null) else state
        }.onEach { current = it }

    fun retry() {
        attempt.value++
    }

    /** The first show happens while the first read still runs: do not read twice. */
    fun readAgain() {
        if (current != GalleryUiState.Loading) retry()
    }

    fun dismissRefreshFailure() {
        dismissedFailure.value = failures
    }

    private fun List<GalleryItem>.toUiState(): GalleryUiState.Loaded {
        if (isEmpty()) return GalleryUiState.Empty()
        val sections =
            groupByDate(this, clock.get()).map { section ->
                val cards = section.items.map { GalleryItemUi(it.id, it.name, it.savedAt, it.previewPath) }
                GallerySectionUi(section.group, cards.toImmutableList())
            }
        return GalleryUiState.Content(sections.toImmutableList(), itemCount = size)
    }

    private fun GalleryUiState.Loaded.failed(number: Int?): GalleryUiState.Loaded =
        when (this) {
            is GalleryUiState.Empty -> copy(refreshFailure = number)
            is GalleryUiState.Content -> copy(refreshFailure = number)
        }
}
