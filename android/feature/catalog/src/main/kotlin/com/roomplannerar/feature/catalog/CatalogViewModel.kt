package com.roomplannerar.feature.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.data.catalog.CatalogImages
import com.roomplannerar.core.data.catalog.CatalogRepository
import com.roomplannerar.core.data.catalog.CatalogState
import com.roomplannerar.core.data.connectivity.ManualRetryDecision
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

internal const val STOP_TIMEOUT_MILLIS = 5_000L

@HiltViewModel
class CatalogViewModel
    @Inject
    constructor(
        private val repository: CatalogRepository,
        val images: CatalogImages,
    ) : ViewModel() {
        private val stillOffline = MutableStateFlow(false)

        val uiState: StateFlow<CatalogUiState> =
            combine(
                // The hint belongs to the offline state: it is gone once anything else was shown.
                repository.state.onEach { if (it != CatalogState.Offline) stillOffline.value = false },
                stillOffline,
            ) { state, hint -> state.toUiState(hint) }
                .stateIn(
                    viewModelScope,
                    SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    repository.state.replayCache
                        .firstOrNull()
                        ?.toUiState(false) ?: CatalogUiState.Starting,
                )

        /** [CatalogAction.OpenCategory] and [CatalogAction.Back] are navigation: the route handles them. */
        fun onAction(action: CatalogAction) {
            when (action) {
                is CatalogAction.SelectRoom -> {
                    select(action.roomId)
                }

                CatalogAction.Retry -> {
                    retry()
                }

                is CatalogAction.OpenCategory, CatalogAction.Back -> {}
            }
        }

        private fun select(roomId: String) {
            val content = repository.state.replayCache.firstOrNull() as? CatalogState.Content ?: return
            content.catalog.rooms
                .firstOrNull { it.id == roomId }
                ?.let(repository::selectRoom)
        }

        private fun retry() {
            viewModelScope.launch {
                if (repository.retry() == ManualRetryDecision.StillOffline) stillOffline.value = true
            }
        }
    }
