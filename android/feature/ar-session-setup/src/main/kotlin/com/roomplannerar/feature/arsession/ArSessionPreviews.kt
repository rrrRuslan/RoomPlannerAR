package com.roomplannerar.feature.arsession

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.session.TrackingLimitedReason
import com.roomplannerar.core.ar.session.TrackingState
import com.roomplannerar.core.ar.setup.GridHint
import com.roomplannerar.core.ar.setup.SceneSetupState
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme

private fun running(
    setup: SceneSetupState,
    tracking: TrackingState = TrackingState.Tracking,
) = ArSessionUiState.Running(setup, tracking)

private class States : PreviewParameterProvider<ArSessionUiState> {
    override val values =
        sequenceOf(
            ArSessionUiState.Starting,
            running(SceneSetupState.StartPosition(), TrackingState.Limited(TrackingLimitedReason.INITIALIZING)),
            running(SceneSetupState.StartPosition(actionsEnabled = true)),
            running(SceneSetupState.Instruction),
            running(SceneSetupState.Scanning(progressPercent = 40)),
            running(SceneSetupState.Scanning(40, GridHint.LOOK_AT_SCANNED_AREA)),
            running(SceneSetupState.Scanning(40, GridHint.OFFER_RESTART)),
            running(SceneSetupState.Completed),
            running(SceneSetupState.ReadyForPlacement),
            ArSessionUiState.Failed(ArSessionError.RUNTIME_FAILED),
        )
}

@Preview
@Composable
private fun ScreenPreview(
    @PreviewParameter(States::class) state: ArSessionUiState,
) {
    RoomPlannerTheme { ArSessionScreen(state, onAction = {}) }
}
