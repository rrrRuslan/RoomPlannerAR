package com.roomplannerar.feature.consent

import androidx.compose.runtime.Immutable

@Immutable
data class PrivacyUiState(
    val on: Boolean,
    /** The last change was not saved; said once. */
    val failure: PrivacyFailure? = null,
)

/** What the previous decision, which still applies, was. */
enum class PrivacyFailure { StillOn, StillOff }

sealed interface PrivacyAction {
    data object Back : PrivacyAction

    data class Switch(
        val on: Boolean,
    ) : PrivacyAction

    data object FailureShown : PrivacyAction
}
