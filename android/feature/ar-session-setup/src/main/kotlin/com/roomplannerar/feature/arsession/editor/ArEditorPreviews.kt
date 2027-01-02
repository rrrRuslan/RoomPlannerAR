package com.roomplannerar.feature.arsession.editor

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.roomplannerar.core.ar.placement.PlacementSurface
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.feature.arsession.ArCard
import com.roomplannerar.feature.arsession.ArHintCard

private class EditorStates : PreviewParameterProvider<ArEditorUiState> {
    override val values =
        sequenceOf(
            ArEditorUiState(),
            ArEditorUiState(addEnabled = false, adding = true),
            ArEditorUiState(panel = EditorPanel.Pending(confirmReady = false)),
            ArEditorUiState(panel = EditorPanel.Pending(confirmReady = true)),
            ArEditorUiState(
                panel = EditorPanel.Pending(confirmReady = false),
                notice = EditorNotice(1, EditorMessage.NeedsSurface(PlacementSurface.WALL)),
            ),
            ArEditorUiState(notice = EditorNotice(1, EditorMessage.AddFailed)),
            ArEditorUiState(panel = EditorPanel.Selected),
            ArEditorUiState(tip = EditorTip(EditorTipSet.BASICS, step = 2)),
            ArEditorUiState(panel = EditorPanel.Selected, tip = EditorTip(EditorTipSet.EDITING, step = 0)),
        )
}

@Preview
@Preview(fontScale = 2f)
@Composable
private fun EditorPreview(
    @PreviewParameter(EditorStates::class) state: ArEditorUiState,
) {
    RoomPlannerTheme { ArEditorScreen(state, onAction = {}) }
}

@Preview
@Composable
private fun LostTrackingPreview() {
    RoomPlannerTheme {
        ArEditorLostScreen(startView = { null }, onCancel = {}) { ArHintCard(ArCard.SlowDown) }
    }
}

@Preview
@Composable
private fun DiscardDialogPreview() {
    RoomPlannerTheme { DiscardDialog(onAction = {}) }
}
