package com.roomplannerar.feature.arentry

import com.roomplannerar.core.data.model.GalleryItemKind

/** Why AR cannot start (ar-session.md, 1.2). */
enum class ArBlock { Offline, ServicesOffline, CheckFailed, ServicesFailed, Unsupported }

sealed interface ArEntryUiState {
    data object Idle : ArEntryUiState

    /** The device is being checked: the create action shows progress, "Back" drops the action. */
    data object Busy : ArEntryUiState

    /** Every step is done and the AR screen is opening. */
    data object Opening : ArEntryUiState

    /** Google Play Services for AR are being installed. [retried] is the blocking screen that asked for it. */
    data class Installing(
        val retried: ArBlock? = null,
    ) : ArEntryUiState

    /** The user refused the installation. */
    data object ServicesDeclined : ArEntryUiState

    data class Blocked(
        val reason: ArBlock,
        val retrying: Boolean = false,
    ) : ArEntryUiState

    data object CameraExplanation : ArEntryUiState

    data class Camera(
        val dialog: CameraDialog,
    ) : ArEntryUiState

    data object LowerAccuracyWarning : ArEntryUiState
}

sealed interface ArEntryAction {
    data class Start(
        val kind: GalleryItemKind,
    ) : ArEntryAction

    data object Retry : ArEntryAction

    /** "Continue" on the explanation. */
    data object Continue : ArEntryAction

    /** The answer to [ArEntryEffect.ReadCamera]. */
    data class CameraRead(
        val facts: CameraFacts,
    ) : ArEntryAction

    /** The system request is over. */
    data class CameraResult(
        val facts: CameraFacts,
        /** How long after the request the answer came. */
        val answerMillis: Long = Long.MAX_VALUE,
    ) : ArEntryAction

    data object OpenSettings : ArEntryAction

    data object SettingsNotOpened : ArEntryAction

    data object GotIt : ArEntryAction

    /** "Close", "OK", "Cancel" or "Back": the started action is dropped. */
    data object Cancel : ArEntryAction

    /** The main screen is visible again. */
    data object Shown : ArEntryAction
}

/** What only the screen can do. */
sealed interface ArEntryEffect {
    data object ReadCamera : ArEntryEffect

    data object RequestCamera : ArEntryEffect

    data object OpenSettings : ArEntryEffect

    data class OpenAr(
        val kind: GalleryItemKind,
    ) : ArEntryEffect
}
