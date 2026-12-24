package com.roomplannerar.feature.arsession

import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.session.TrackingState
import com.roomplannerar.core.ar.setup.GridHint
import com.roomplannerar.core.ar.setup.SceneSetupState

/** The AR screen of a new design. */
sealed interface ArSessionUiState {
    data object Starting : ArSessionUiState

    data class Running(
        val setup: SceneSetupState,
        val tracking: TrackingState,
    ) : ArSessionUiState

    data class Failed(
        val error: ArSessionError,
    ) : ArSessionUiState
}

/** What the person asks for. [Cancel] is also the system back before the scene is ready, [Close] after. */
enum class ArSessionAction { Cancel, Scan, Skip, Ok, Restart, Retry, Close }

/** The button in the middle of the control row. */
sealed interface ArCenter {
    data class Scan(
        val enabled: Boolean,
    ) : ArCenter

    data class Progress(
        val percent: Int,
    ) : ArCenter

    data object Restart : ArCenter

    data object Ok : ArCenter
}

/** The card and the controls of a running session (ar-session.md, 3). */
data class ArLayout(
    val card: ArCard?,
    val center: ArCenter?,
    /** Null: there is no "Skip"; otherwise whether it works. */
    val skip: Boolean? = null,
)

/**
 * A pure function of the state. [hint] is the tracking hint on screen, which may outlive the limited tracking;
 * [readyMessage] is whether "Your scene is ready" is still shown.
 */
fun layoutOf(
    state: ArSessionUiState.Running,
    hint: ArCard?,
    readyMessage: Boolean,
): ArLayout =
    when (val setup = state.setup) {
        is SceneSetupState.StartPosition -> {
            val enabled = setup.actionsEnabled && state.tracking.isTracking
            ArLayout(hint ?: ArCard.StartPosition, ArCenter.Scan(enabled), skip = enabled)
        }

        SceneSetupState.Instruction -> {
            ArLayout(hint ?: ArCard.Instruction, ArCenter.Progress(0))
        }

        is SceneSetupState.Scanning -> {
            scanning(setup, hint)
        }

        SceneSetupState.Completed -> {
            ArLayout(hint ?: ArCard.Success, ArCenter.Ok)
        }

        SceneSetupState.ReadyForPlacement -> {
            ArLayout(hint ?: ArCard.SceneReady.takeIf { readyMessage }, center = null)
        }
    }

private fun scanning(
    setup: SceneSetupState.Scanning,
    hint: ArCard?,
): ArLayout {
    val card =
        when (setup.gridHint) {
            GridHint.NONE -> null
            GridHint.LOOK_AT_SCANNED_AREA -> ArCard.LookAtScanned
            GridHint.OFFER_RESTART -> ArCard.OfferRestart
        }
    val restart = setup.gridHint == GridHint.OFFER_RESTART
    return ArLayout(hint ?: card, if (restart) ArCenter.Restart else ArCenter.Progress(setup.progressPercent))
}
