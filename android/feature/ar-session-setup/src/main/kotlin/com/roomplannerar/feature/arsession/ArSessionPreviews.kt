package com.roomplannerar.feature.arsession

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.ar.session.ArTracking
import com.roomplannerar.core.ar.setup.GridHint
import com.roomplannerar.core.ar.setup.SceneSetupState
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme

private fun running(
    setup: SceneSetupState,
    tracking: ArTracking = ArTracking.NORMAL,
) = ArSessionState.Running(tracking, setup)

private class States : PreviewParameterProvider<ArSessionState> {
    override val values =
        sequenceOf(
            ArSessionState.Starting,
            running(SceneSetupState.StartPosition(), ArTracking.INITIALIZING),
            running(SceneSetupState.StartPosition(actionsEnabled = true)),
            running(SceneSetupState.Instruction),
            running(SceneSetupState.Scanning(progressPercent = 40)),
            running(SceneSetupState.Scanning(40, GridHint.LOOK_AT_SCANNED_AREA)),
            running(SceneSetupState.Scanning(40, GridHint.OFFER_RESTART)),
            running(SceneSetupState.Completed),
            running(SceneSetupState.ReadyForPlacement),
            ArSessionState.Failed(ArSessionError.RUNTIME_FAILED),
        )
}

@Preview
@Composable
private fun ScreenPreview(
    @PreviewParameter(States::class) state: ArSessionState,
) {
    RoomPlannerTheme { ArSessionScreen(state, onAction = {}) }
}
