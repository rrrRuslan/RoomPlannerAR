package com.roomplannerar.feature.consent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.data.consent.ConsentDecision
import com.roomplannerar.core.data.consent.ConsentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The consent request of the first launch: one answer, saved once. */
@HiltViewModel
class ConsentViewModel
    @Inject
    constructor(
        private val consent: ConsentRepository,
    ) : ViewModel() {
        private val state = MutableStateFlow(ConsentUiState())
        val uiState: StateFlow<ConsentUiState> = state.asStateFlow()

        private var answering = false

        init {
            // Also an answer this view model did not save: the activity may have been destroyed between the write
            // and the step on, or during the write.
            viewModelScope.launch {
                consent.status.first { it.saving == null && it.record.decision != ConsentDecision.Unanswered }
                state.update { it.copy(done = true) }
            }
        }

        fun onAction(action: ConsentAction) {
            when (action) {
                ConsentAction.Allow -> answer(granted = true)
                ConsentAction.Deny -> answer(granted = false)
                ConsentAction.ContinueAfterFailure -> state.update { it.copy(saveFailed = false, done = true) }
            }
        }

        private fun answer(granted: Boolean) {
            // Further taps do nothing while the answer is being saved, and after it.
            if (answering) return
            answering = true
            viewModelScope.launch {
                val saved = consent.decide(granted)
                // The dialog says it here: "Privacy" has nothing to add.
                if (!saved) consent.failureShown()
                state.update { if (saved) it.copy(done = true) else it.copy(saveFailed = true) }
            }
        }
    }
