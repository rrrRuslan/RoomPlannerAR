package com.roomplannerar.feature.arsession

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme

private class Cards : PreviewParameterProvider<ArCard> {
    override val values = ArCard.entries.asSequence()
}

private class Errors : PreviewParameterProvider<ArSessionError> {
    override val values = sequenceOf(ArSessionError.CAMERA_UNAVAILABLE, ArSessionError.RUNTIME_FAILED)
}

@Preview
@Composable
private fun CardPreview(
    @PreviewParameter(Cards::class) card: ArCard,
) {
    RoomPlannerTheme { ArHintCard(card) }
}

@Preview
@Composable
private fun StartingPreview() {
    RoomPlannerTheme { ArStartingScreen() }
}

@Preview
@Composable
private fun FailurePreview(
    @PreviewParameter(Errors::class) error: ArSessionError,
) {
    RoomPlannerTheme { ArFailureScreen(error, onRetry = {}, onClose = {}) }
}
