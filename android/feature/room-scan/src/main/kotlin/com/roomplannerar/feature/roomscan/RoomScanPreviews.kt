package com.roomplannerar.feature.roomscan

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.scan.CornerReticle
import com.roomplannerar.core.ar.scan.HeightProblem
import com.roomplannerar.core.ar.scan.ScanHint
import com.roomplannerar.core.ar.scan.ScanStep
import com.roomplannerar.core.ar.scan.WallHeight
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme

private class States : PreviewParameterProvider<RoomScanUiState> {
    override val values =
        SampleScans.run {
            sequenceOf(
                RoomScanUiState.Starting,
                RoomScanUiState.StartFailed,
                RoomScanUiState.Tips,
                scanning(corners(0, CornerReticle.NO_FLOOR)),
                scanning(corners(2)),
                scanning(corners(2).copy(hint = ScanHint.LOW_LIGHT)),
                scanning(corners(2)).copy(notice = ScanNotice(ScanNotice.Kind.THREE_CORNERS_NEEDED)),
                scanning(corners(4, CornerReticle.CLOSES_OUTLINE)),
                scanning(outline),
                scanning(outline.copy(wallHeight = WallHeight(null, HeightProblem.OUT_OF_RANGE))),
                scanning(outline).copy(isChoosingOpening = true),
                scanning(outline.copy(step = ScanStep.MarkingOpening(OpeningType.DOOR, isOnWall = true))),
                sheet(),
                scanning(corners(2)).copy(isDiscardAsked = true),
                RoomScanUiState.Interrupted,
                RoomScanUiState.Processing,
                RoomScanUiState.ProcessingFailed,
                RoomScanUiState.Preview(room),
                RoomScanUiState.Preview(room, isDiscardAsked = true),
                RoomScanUiState.Preview(room, naming = Naming()),
                RoomScanUiState.Preview(room, naming = Naming("ab", error = NameError.WRONG_LENGTH)),
                RoomScanUiState.Preview(room, naming = Naming("Kitchen", isSaving = true)),
                RoomScanUiState.Preview(room, naming = Naming("Kitchen", error = NameError.NOT_ENOUGH_STORAGE)),
            )
        }
}

@Preview
@Composable
private fun ScreenPreview(
    @PreviewParameter(States::class) state: RoomScanUiState,
) {
    val context = LocalContext.current
    RoomPlannerTheme { RoomScanScreen(state, LengthFormat(context, SampleScans.metric), onAction = {}) }
}
