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

        /** "Retry" without a connection is being handled: the screen stays offline through it. */
        private val retryingOffline = MutableStateFlow(false)

        /**
         * Null until the device profile is read once. Only true offers the Scans section: an unknown profile shows
         * none.
         */
        private val scans = MutableStateFlow<Boolean?>(null)
        private var check: Job? = null

        val uiState: StateFlow<GuideUiState> =
            combine(
                // The hint of "Retry" is gone once anything but a failure was shown.
                repository.state.onEach {
                    if (it != GuideState.Offline && it != GuideState.Error && !retryingOffline.value) {
                        stillOffline.value = false
                    }
                },
                stillOffline,
                retryingOffline,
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
                val decision =
                    repository.retry(
                        onStillOffline = {
                            stillOffline.value = true
                            retryingOffline.value = true
                        },
                    )
                retryingOffline.value = false
                if (decision == ManualRetryDecision.StillOffline) stillOffline.value = true
            }
        }

        private fun checkScans() {
            if (scans.value == true || check?.isActive == true) return
            check = viewModelScope.launch { scans.value = capabilities.check().scansAvailable }
        }

        private fun toUiState(
            state: GuideState,
            hint: Boolean,
            retrying: Boolean,
            scansAvailable: Boolean?,
        ): GuideUiState =
            when {
                retrying -> GuideUiState.Offline(stillOffline = true)

                state == GuideState.Loading -> GuideUiState.Loading

                state == GuideState.Offline -> GuideUiState.Offline(stillOffline = hint)

                // "Retry" without a connection ends in the offline state.
                state is GuideState.Content -> content(state, scansAvailable)

                hint -> GuideUiState.Offline(stillOffline = true)

                else -> GuideUiState.Error
            }

        private fun content(
            state: GuideState.Content,
            scansAvailable: Boolean?,
        ): GuideUiState {
            val sections =
                state.topics
                    .filter { scansAvailable == true || it.section != GuideSection.Scans }
                    .groupBy { it.section }
                    .map { (section, topics) ->
                        SectionUi(section, topics.map { TopicUi(it.id, it.title, it.iconUrl) }.toImmutableList())
                    }
            val pending = scansAvailable == null
            return if (sections.isEmpty()) {
                GuideUiState.Empty(pending)
            } else {
                GuideUiState.Content(sections.toImmutableList(), pending)
            }
        }
    }
