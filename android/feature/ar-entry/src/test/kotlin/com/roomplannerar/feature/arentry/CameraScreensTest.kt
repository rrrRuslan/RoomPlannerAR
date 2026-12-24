package com.roomplannerar.feature.arentry

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class CameraScreensTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(
        dark: Boolean = false,
        fontScale: Float = 1f,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        composeRule.setContent { RoomPlannerTheme(darkTheme = dark) { Surface { content() } } }
    }

    private fun snapshot(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        show(dark, fontScale, content)
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    private fun explanation(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) = snapshot(name, dark, fontScale) { CameraExplanationScreen(onContinue = {}, onBack = {}) }

    private fun dialog(
        name: String,
        dialog: CameraDialog,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) = snapshot(name, dark, fontScale) { CameraDialogContent(dialog, onDismiss = {}, onOpenSettings = {}) }

    @Test
    fun permissions_ExplanationPrecedesTheFirstSystemRequest_light() = explanation("camera_explanation")

    @Test
    fun permissions_ExplanationPrecedesTheFirstSystemRequest_dark() =
        explanation("camera_explanation_dark", dark = true)

    @Test
    fun permissions_ExplanationPrecedesTheFirstSystemRequest_font() =
        explanation("camera_explanation_font", fontScale = 2f)

    @Test
    fun permissions_DeniedPermissionOffersAWayToSettings_light() = dialog("camera_settings", CameraDialog.Settings)

    @Test
    fun permissions_DeniedPermissionOffersAWayToSettings_dark() =
        dialog("camera_settings_dark", CameraDialog.Settings, dark = true)

    @Test
    fun permissions_DeniedPermissionOffersAWayToSettings_font() =
        dialog("camera_settings_font", CameraDialog.Settings, fontScale = 2f)

    @Test
    fun permissions_DeniedPermissionOffersAWayToSettings_notOpened() =
        dialog("camera_settings_not_opened", CameraDialog.SettingsNotOpened)

    @Test
    fun permissions_PermissionBlockedByPolicyIsReportedWithoutSettings_light() =
        dialog("camera_blocked", CameraDialog.BlockedByPolicy)

    @Test
    fun permissions_DeniedPermissionOffersAWayToSettings_actions() {
        val pressed = mutableListOf<String>()
        show {
            CameraDialogContent(
                CameraDialog.Settings,
                onDismiss = { pressed += "cancel" },
                onOpenSettings = { pressed += "settings" },
            )
        }

        composeRule.onNodeWithText("Open Settings").performClick()
        composeRule.onNodeWithText("Cancel").performClick()

        assertEquals(listOf("settings", "cancel"), pressed)
    }

    @Test
    fun permissions_PermissionBlockedByPolicyIsReportedWithoutSettings_onlyOk() {
        show { CameraDialogContent(CameraDialog.BlockedByPolicy, onDismiss = {}, onOpenSettings = {}) }

        composeRule.onNodeWithText("OK").assertExists()
        composeRule.onNodeWithText("Open Settings").assertDoesNotExist()
    }
}
