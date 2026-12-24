package com.roomplannerar.feature.arentry

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme

@Composable
private fun Blocked(
    reason: ArBlock,
    retrying: Boolean = false,
) {
    RoomPlannerTheme { ArBlockedScreen(ArEntryUiState.Blocked(reason, retrying), onRetry = {}, onClose = {}) }
}

@Preview(showBackground = true)
@Composable
private fun OfflinePreview() = Blocked(ArBlock.Offline)

@Preview(showBackground = true)
@Composable
private fun RetryingPreview() = Blocked(ArBlock.Offline, retrying = true)

@Preview(showBackground = true)
@Composable
private fun ServicesOfflinePreview() = Blocked(ArBlock.ServicesOffline)

@Preview(showBackground = true)
@Composable
private fun CheckFailedPreview() = Blocked(ArBlock.CheckFailed)

@Preview(showBackground = true)
@Composable
private fun ServicesFailedPreview() = Blocked(ArBlock.ServicesFailed)

@Preview(showBackground = true)
@Composable
private fun UnsupportedPreview() = Blocked(ArBlock.Unsupported)

@Preview
@Composable
private fun LowerAccuracyPreview() {
    RoomPlannerTheme { LowerAccuracyWarning(onGotIt = {}) }
}
