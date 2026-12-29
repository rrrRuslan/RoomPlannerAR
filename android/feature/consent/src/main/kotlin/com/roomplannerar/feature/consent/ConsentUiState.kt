package com.roomplannerar.feature.consent

import androidx.compose.runtime.Immutable

@Immutable
data class ConsentUiState(
    /** The answer could not be saved: the dialog is up. */
    val saveFailed: Boolean = false,
    /** The request is over: go on. */
    val done: Boolean = false,
)

sealed interface ConsentAction {
    data object Allow : ConsentAction

    data object Deny : ConsentAction

    data object ContinueAfterFailure : ConsentAction
}
