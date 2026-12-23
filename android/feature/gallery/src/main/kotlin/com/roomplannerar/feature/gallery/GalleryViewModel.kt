package com.roomplannerar.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.data.gallery.groupByDate
import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.data.repository.GalleryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import javax.inject.Inject
import javax.inject.Provider

@HiltViewModel
class GalleryViewModel
    @Inject
    constructor(
        private val repository: GalleryRepository,
        private val clock: Provider<Clock>,
    ) : ViewModel() {
        private val loadAttempt = MutableStateFlow(0)
        private val dismissedFailure = MutableStateFlow(0)

        /** What the last successful read showed; it stays on screen when a later refresh fails. */
        private var lastLoaded: GalleryUiState.Loaded? = null
        private var failures = 0

        private val storage =
            loadAttempt.flatMapLatest {
                repository
                    .observeItems(GalleryItemKind.Design)
                    .map<List<GalleryItem>, GalleryUiState> { items -> items.toUiState().also { lastLoaded = it } }
                    .catch { emit(lastLoaded?.failed(++failures) ?: GalleryUiState.Error) }
                    .onStart { if (lastLoaded == null) emit(GalleryUiState.Loading) }
            }

        val uiState: StateFlow<GalleryUiState> =
            combine(storage, dismissedFailure) { state, dismissed ->
                val loaded = state as? GalleryUiState.Loaded
                if (loaded?.refreshFailure == dismissed) loaded.failed(null) else state
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), GalleryUiState.Loading)

        fun onAction(action: GalleryAction) {
            when (action) {
                GalleryAction.Retry -> {
                    loadAttempt.value++
                }

                // The first show happens while the first read still runs: do not read twice.
                GalleryAction.ScreenShown -> {
                    if (uiState.value != GalleryUiState.Loading) loadAttempt.value++
                }

                GalleryAction.RefreshErrorDismissed -> {
                    dismissedFailure.value = failures
                }
            }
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

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
