package com.roomplannerar.feature.guide

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.ar.capability.DeviceCapabilityChecker
import com.roomplannerar.core.data.connectivity.ConnectivityMonitor
import com.roomplannerar.core.data.connectivity.ManualRetryDecision
import com.roomplannerar.core.data.guide.GuideIcons
import com.roomplannerar.core.data.guide.GuideRepository
import com.roomplannerar.core.data.guide.GuideSection
import com.roomplannerar.core.data.guide.GuideState
import com.roomplannerar.core.data.images.PictureStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STOP_TIMEOUT_MILLIS = 5_000L

@HiltViewModel
class GuideViewModel
    @Inject
    constructor(
        private val repository: GuideRepository,
        private val capabilities: DeviceCapabilityChecker,
        connectivity: ConnectivityMonitor,
        @GuideIcons val icons: PictureStore,
    ) : ViewModel() {
        private val stillOffline = MutableStateFlow(false)

        /** False until the device profile confirms the scans mode: an unknown profile shows no Scans section. */
        private val scans = MutableStateFlow(false)
        private var check: Job? = null

        val uiState: StateFlow<GuideUiState> =
            combine(
                // The hint of "Retry" is gone once anything but a failure was shown.
                repository.state.onEach {
                    if (it != GuideState.Offline && it != GuideState.Error) stillOffline.value = false
                },
                stillOffline,
                scans,
                ::toUiState,
            ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), GuideUiState.Starting)

        init {
            // Read at once, and again when the connection changes: some devices cannot tell what they support
            // without a network.
            viewModelScope.launch { connectivity.isOnline.collect { checkScans() } }
        }

        /** The menu is shown again: a profile that was not confirmed is read again. */
        fun onShown() = checkScans()

        /** [GuideAction.OpenTopic] and [GuideAction.Back] are navigation: the route handles them. */
        fun onAction(action: GuideAction) {
            if (action != GuideAction.Retry) return
            viewModelScope.launch {
                if (repository.retry() == ManualRetryDecision.StillOffline) stillOffline.value = true
            }
        }

        private fun checkScans() {
            if (scans.value || check?.isActive == true) return
            check = viewModelScope.launch { scans.value = capabilities.check().scansAvailable }
        }

        private fun toUiState(
            state: GuideState,
            hint: Boolean,
            scansAvailable: Boolean,
        ): GuideUiState =
            when (state) {
                GuideState.Loading -> GuideUiState.Loading

                GuideState.Offline -> GuideUiState.Offline(stillOffline = hint)

                // "Retry" without a connection ends in the offline state.
                GuideState.Error -> if (hint) GuideUiState.Offline(stillOffline = true) else GuideUiState.Error

                is GuideState.Content -> content(state, scansAvailable)
            }

        private fun content(
            state: GuideState.Content,
            scansAvailable: Boolean,
        ): GuideUiState {
            val sections =
                state.topics
                    .filter { scansAvailable || it.section != GuideSection.Scans }
                    .groupBy { it.section }
                    .map { (section, topics) ->
                        SectionUi(section, topics.map { TopicUi(it.id, it.title, it.iconUrl) }.toImmutableList())
                    }
            return if (sections.isEmpty()) GuideUiState.Empty else GuideUiState.Content(sections.toImmutableList())
        }
    }
