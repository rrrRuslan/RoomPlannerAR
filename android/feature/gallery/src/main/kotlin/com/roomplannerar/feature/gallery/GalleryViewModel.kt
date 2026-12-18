package com.roomplannerar.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.repository.GalleryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class GalleryViewModel
    @Inject
    constructor(
        private val repository: GalleryRepository,
    ) : ViewModel() {
        private val loadAttempt = MutableStateFlow(0)

        /** Last successfully loaded content; it stays on screen when a later refresh fails. */
        private var lastContent: GalleryUiState.Content? = null

        val uiState: StateFlow<GalleryUiState> =
            loadAttempt
                .flatMapLatest {
                    repository
                        .observeItems()
                        .map { items -> items.toUiState().also { lastContent = it as? GalleryUiState.Content } }
                        .catch { emit(lastContent?.copy(refreshFailed = true) ?: GalleryUiState.Error) }
                        .onStart { if (lastContent == null) emit(GalleryUiState.Loading) }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), GalleryUiState.Loading)

        fun onAction(action: GalleryAction) {
            when (action) {
                GalleryAction.Retry -> loadAttempt.value++
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }

private fun List<GalleryItem>.toUiState(): GalleryUiState =
    if (isEmpty()) {
        GalleryUiState.Empty
    } else {
        GalleryUiState.Content(map { GalleryItemUi(id = it.id, name = it.name) }.toImmutableList())
    }
