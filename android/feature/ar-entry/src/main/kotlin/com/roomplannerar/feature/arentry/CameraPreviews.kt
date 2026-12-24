package com.roomplannerar.feature.arentry

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme

@Preview(showBackground = true)
@Composable
private fun CameraExplanationPreview() {
    RoomPlannerTheme { CameraExplanationScreen(onContinue = {}, onBack = {}) }
}

@Preview
@Composable
private fun CameraSettingsDialogPreview() {
    RoomPlannerTheme { CameraDialogContent(CameraDialog.Settings, onDismiss = {}, onOpenSettings = {}) }
}

@Preview
@Composable
private fun CameraSettingsNotOpenedPreview() {
    RoomPlannerTheme { CameraDialogContent(CameraDialog.SettingsNotOpened, onDismiss = {}, onOpenSettings = {}) }
}

@Preview
@Composable
private fun ServicesNeededPreview() {
    RoomPlannerTheme { CameraDialogContent(CameraDialog.ServicesNeeded, onDismiss = {}, onOpenSettings = {}) }
}

@Preview
@Composable
private fun CameraBlockedPreview() {
    RoomPlannerTheme { CameraDialogContent(CameraDialog.BlockedByPolicy, onDismiss = {}, onOpenSettings = {}) }
}
