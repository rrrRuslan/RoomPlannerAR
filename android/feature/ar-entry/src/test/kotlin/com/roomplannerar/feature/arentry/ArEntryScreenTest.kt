package com.roomplannerar.feature.arentry

import android.Manifest
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.ar.capability.ArServicesInstallResult
import com.roomplannerar.core.ar.capability.ArServicesState
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class ArEntryScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun snapshot(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        composeRule.mainClock.autoAdvance = false // the retry spinner never stops
        composeRule.setContent { RoomPlannerTheme(darkTheme = dark) { Surface { content() } } }
        composeRule.mainClock.advanceTimeBy(SETTLE_MILLIS)
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    private fun blocked(
        name: String,
        reason: ArBlock,
        dark: Boolean = false,
        fontScale: Float = 1f,
        retrying: Boolean = false,
    ) = snapshot(name, dark, fontScale) {
        ArBlockedScreen(ArEntryUiState.Blocked(reason, retrying), onRetry = {}, onClose = {})
    }

    private fun warning(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) = snapshot(name, dark, fontScale) { LowerAccuracyWarning(onGotIt = {}) }

    @Test
    fun deviceSupport_UnsupportedDeviceState_light() = blocked("ar_unsupported", ArBlock.Unsupported)

    @Test
    fun deviceSupport_UnsupportedDeviceState_dark() =
        blocked("ar_unsupported_dark", ArBlock.Unsupported, dark = true)

    @Test
    fun deviceSupport_UnsupportedDeviceState_font() =
        blocked("ar_unsupported_font", ArBlock.Unsupported, fontScale = 2f)

    @Test
    fun deviceSupport_OnDeviceArSupportDetection_offline() = blocked("ar_offline", ArBlock.Offline)

    @Test
    fun deviceSupport_OnDeviceArSupportDetection_retrying() =
        blocked("ar_offline_retrying", ArBlock.Offline, retrying = true)

    @Test
    fun deviceSupport_OnDeviceArSupportDetection_checkFailed() = blocked("ar_check_failed", ArBlock.CheckFailed)

    @Test
    fun deviceSupport_ArcoreServicesInstallAndUpdateOnAndroid_offline() =
        blocked("ar_services_offline", ArBlock.ServicesOffline)

    @Test
    fun deviceSupport_ArcoreServicesInstallAndUpdateOnAndroid_failed() =
        blocked("ar_services_failed", ArBlock.ServicesFailed)

    @Test
    fun onboarding_LowerAccuracyWarningBeforeTheFirstArSession_light() = warning("lower_accuracy")

    @Test
    fun onboarding_LowerAccuracyWarningBeforeTheFirstArSession_dark() = warning("lower_accuracy_dark", dark = true)

    @Test
    fun onboarding_LowerAccuracyWarningBeforeTheFirstArSession_font() =
        warning("lower_accuracy_font", fontScale = 2f)

    @Test
    fun arSessionSetup_exitBeforeTheSessionIsReady_systemBackDuringTheDeviceCheck() {
        val actions = mutableListOf<ArEntryAction>()
        composeRule.setContent { ArEntryScreen(ArEntryUiState.Busy) { actions += it } }

        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }

        assertEquals(listOf<ArEntryAction>(ArEntryAction.Cancel), actions)
    }

    @Test
    fun deviceSupport_LowerAccuracyWarningEligibility_shownBeforeArOpens() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.CAMERA)
        val viewModel =
            ArEntryViewModel(
                FakeChecker(noDepth),
                FakeInstaller(),
                CameraPermission(FakeFlag(), FakeFlag()),
                FakeFlag(),
            )
        val opened = mutableListOf<GalleryItemKind>()
        composeRule.setContent {
            RoomPlannerTheme {
                ArEntryRoute(onOpenAr = { opened += it }, viewModel = viewModel) { _, _, start ->
                    TextButton(onClick = { start(GalleryItemKind.Design) }) { Text("Create") }
                }
            }
        }

        composeRule.onNodeWithText("Create").performClick()
        composeRule.onNodeWithText("Lower accuracy on this device").assertExists()
        assertEquals(emptyList<GalleryItemKind>(), opened)
        composeRule.onNodeWithText("Got it").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(GalleryItemKind.Design), opened)
    }

    @Test
    fun deviceSupport_ArcoreServicesInstallAndUpdateOnAndroid_declinedExplains() {
        val missing = FakeChecker(ready.copy(arServices = ArServicesState.NOT_INSTALLED))
        val installer = FakeInstaller(ArServicesInstallResult.DECLINED)
        val viewModel =
            ArEntryViewModel(missing, installer, CameraPermission(FakeFlag(), FakeFlag()), FakeFlag())
        composeRule.setContent {
            RoomPlannerTheme {
                ArEntryRoute(onOpenAr = {}, viewModel = viewModel) { _, _, start ->
                    TextButton(onClick = { start(GalleryItemKind.Design) }) { Text("Create") }
                }
            }
        }

        composeRule.onNodeWithText("Create").performClick()
        composeRule.onNodeWithText("AR services needed").assertExists()
        composeRule.onNodeWithText("OK").performClick()

        composeRule.onNodeWithText("AR services needed").assertDoesNotExist()
        assertEquals(1, installer.calls)
    }

    @Test
    fun deviceSupport_ArcoreServicesInstallAndUpdateOnAndroid_dialogLight() =
        snapshot("ar_services_needed") {
            CameraDialogContent(CameraDialog.ServicesNeeded, onDismiss = {}, onOpenSettings = {})
        }

    @Test
    fun deviceSupport_ArcoreServicesInstallAndUpdateOnAndroid_dialogDark() =
        snapshot("ar_services_needed_dark", dark = true) {
            CameraDialogContent(CameraDialog.ServicesNeeded, onDismiss = {}, onOpenSettings = {})
        }

    @Test
    fun deviceSupport_ArcoreServicesInstallAndUpdateOnAndroid_dialogFont() =
        snapshot("ar_services_needed_font", fontScale = 2f) {
            CameraDialogContent(CameraDialog.ServicesNeeded, onDismiss = {}, onOpenSettings = {})
        }

    private companion object {
        const val SETTLE_MILLIS = 500L
    }
}
