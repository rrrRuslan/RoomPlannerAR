package com.roomplannerar.feature.gallery

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.ar.capability.DeviceCapabilityChecker
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.data.repository.GalleryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject
import javax.inject.Provider

private const val TAB_KEY = "gallery.tab"
private const val GRID_KEY = "gallery.grid"
private const val QUERY_KEY = "gallery.query"

@HiltViewModel
class GalleryViewModel
    @Inject
    constructor(
        repository: GalleryRepository,
        clock: Provider<Clock>,
        private val savedState: SavedStateHandle,
        capabilities: DeviceCapabilityChecker,
    ) : ViewModel() {
        /** One query for both tabs; the screen owns the text field and reports its changes. */
        private val query = savedState.getStateFlow(QUERY_KEY, "")

        /** The text the search field starts with. */
        val savedQuery: String get() = query.value

        private val designs = GalleryTabReader(GalleryItemKind.Design, repository, clock, query)
        private val scans = GalleryTabReader(GalleryItemKind.Scan, repository, clock, query)
        private val tab = savedState.getStateFlow(TAB_KEY, GalleryTab.Designs)
        private val grid = savedState.getStateFlow(GRID_KEY, false)

        private val selection = GallerySelection()
        private val deletion = GalleryDeletion(repository, viewModelScope)

        private val launching = MutableStateFlow(false)

        private val checkingAr = MutableStateFlow(true)

        init {
            // Only "is the check over" matters here. An unsupported device gets its own screens (device-support).
            viewModelScope.launch {
                capabilities.check()
                checkingAr.value = false
            }
        }

        val page: StateFlow<GalleryPage> =
            combine(
                combine(tab, grid, selection.ids, deletion.state, ::Choices),
                designs.state,
                scans.state,
                launching,
                checkingAr,
            ) { (tab, grid, ids, deletion), designs, scans, launching, checking ->
                val content = if (tab == GalleryTab.Designs) designs else scans
                GalleryPage(tab, content, launching, checking, grid, ids.shownIn(content), deletion)
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                GalleryPage(checkingAr = true),
            )

        private val selected: GalleryTabReader
            get() = if (tab.value == GalleryTab.Designs) designs else scans

        /** True for one caller only until the gallery is shown again: it may open the next screen. */
        fun startLaunch(): Boolean = launching.compareAndSet(expect = false, update = true)

        fun onAction(action: GalleryAction) {
            when (action) {
                is SelectionAction -> {
                    selection.onAction(action)
                }

                is DeletionAction -> {
                    onDeletion(action)
                }

                is GalleryAction.SelectTab -> {
                    savedState[TAB_KEY] = action.tab
                }

                is GalleryAction.SetQuery -> {
                    savedState[QUERY_KEY] = action.query
                }

                GalleryAction.ToggleView -> {
                    savedState[GRID_KEY] = !grid.value
                }

                GalleryAction.Retry -> {
                    selected.retry()
                }

                GalleryAction.Open -> {
                    startLaunch()
                }

                GalleryAction.ScreenShown -> {
                    launching.value = false
                    designs.readAgain()
                    scans.readAgain()
                }

                GalleryAction.RefreshErrorDismissed -> {
                    selected.dismissRefreshFailure()
                }
            }
        }

        private fun onDeletion(action: DeletionAction) {
            when (action) {
                DeletionAction.Request -> deletion.request(page.value)

                DeletionAction.Dismiss -> deletion.dismiss()

                // Selection mode is over as soon as the deletion is confirmed.
                DeletionAction.Confirm -> if (deletion.confirm()) selection.onAction(SelectionAction.End)

                DeletionAction.FailureShown -> deletion.failureShown()

                DeletionAction.CounterFocused -> deletion.counterFocused()
            }
        }

        private data class Choices(
            val tab: GalleryTab,
            val grid: Boolean,
            val selected: Set<String>?,
            val deletion: DeletionState,
        )

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
