package com.roomplannerar.feature.consent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.data.consent.ConsentDecision
import com.roomplannerar.core.data.consent.ConsentRepository
import com.roomplannerar.core.data.consent.ConsentStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * `privacy_settings`: the switch of the one consent. The value is local and read at once; a save that is still going
 * on, or that failed after the screen was left, is shown when it is opened again.
 */
@HiltViewModel
class PrivacyViewModel
    @Inject
    constructor(
        private val consent: ConsentRepository,
    ) : ViewModel() {
        val uiState: StateFlow<PrivacyUiState> =
            consent.status
                .map(::toUiState)
                .stateIn(viewModelScope, SharingStarted.Eagerly, toUiState(consent.status.value))

        fun onAction(action: PrivacyAction) {
            when (action) {
                is PrivacyAction.Switch -> switch(action.on)

                PrivacyAction.FailureShown -> consent.failureShown()

                // Navigation: the route handles it.
                PrivacyAction.Back -> Unit
            }
        }

        private fun switch(on: Boolean) {
            // The switch shows the new position while it is saved, and takes no more taps until then.
            val status = consent.status.value
            if (status.saving != null || on == toUiState(status).on) return
            viewModelScope.launch { consent.decide(on) }
        }

        private fun toUiState(status: ConsentStatus): PrivacyUiState {
            val granted = status.record.decision == ConsentDecision.Granted
            val failure = if (granted) PrivacyFailure.StillOn else PrivacyFailure.StillOff
            return PrivacyUiState(
                on = status.saving ?: granted,
                failure = failure.takeIf { status.failed },
            )
        }
    }
