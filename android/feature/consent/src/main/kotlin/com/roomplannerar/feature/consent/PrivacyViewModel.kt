package com.roomplannerar.feature.consent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.data.consent.ConsentDecision
import com.roomplannerar.core.data.consent.ConsentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** `privacy_settings`: the switch of the one consent. The value is local and read at once. */
@HiltViewModel
class PrivacyViewModel
    @Inject
    constructor(
        private val consent: ConsentRepository,
    ) : ViewModel() {
        private val state =
            MutableStateFlow(PrivacyUiState(on = consent.current().decision == ConsentDecision.Granted))
        val uiState: StateFlow<PrivacyUiState> = state.asStateFlow()

        private var saving = false

        fun onAction(action: PrivacyAction) {
            when (action) {
                is PrivacyAction.Switch -> switch(action.on)

                PrivacyAction.FailureShown -> state.update { it.copy(failure = null) }

                // Navigation: the route handles it.
                PrivacyAction.Back -> Unit
            }
        }

        private fun switch(on: Boolean) {
            val before = state.value.on
            // The switch shows the new position while it is saved, and takes no more taps until then.
            if (saving || on == before) return
            saving = true
            state.value = PrivacyUiState(on = on)
            viewModelScope.launch {
                if (!consent.decide(on)) {
                    val failure = if (before) PrivacyFailure.StillOn else PrivacyFailure.StillOff
                    state.value = PrivacyUiState(on = before, failure = failure)
                }
                saving = false
            }
        }
    }
