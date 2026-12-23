package com.roomplannerar.feature.gallery

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.data.repository.GalleryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import javax.inject.Inject
import javax.inject.Provider

private const val TAB_KEY = "gallery.tab"

@HiltViewModel
class GalleryViewModel
    @Inject
    constructor(
        repository: GalleryRepository,
        clock: Provider<Clock>,
        private val savedState: SavedStateHandle,
    ) : ViewModel() {
        private val designs = GalleryTabReader(GalleryItemKind.Design, repository, clock)
        private val scans = GalleryTabReader(GalleryItemKind.Scan, repository, clock)
        private val tab = savedState.getStateFlow(TAB_KEY, GalleryTab.Designs)

        val page: StateFlow<GalleryPage> =
            combine(tab, designs.state, scans.state) { tab, designsState, scansState ->
                GalleryPage(tab, if (tab == GalleryTab.Designs) designsState else scansState)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), GalleryPage())

        private val selected: GalleryTabReader
            get() = if (tab.value == GalleryTab.Designs) designs else scans

        fun onAction(action: GalleryAction) {
            when (action) {
                is GalleryAction.SelectTab -> {
                    savedState[TAB_KEY] = action.tab
                }

                GalleryAction.Retry -> {
                    selected.retry()
                }

                GalleryAction.ScreenShown -> {
                    designs.readAgain()
                    scans.readAgain()
                }

                GalleryAction.RefreshErrorDismissed -> {
                    selected.dismissRefreshFailure()
                }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
