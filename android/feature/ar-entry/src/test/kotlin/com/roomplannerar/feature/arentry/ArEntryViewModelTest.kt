package com.roomplannerar.feature.arentry

import app.cash.turbine.test
import com.roomplannerar.core.ar.capability.ArServicesState
import com.roomplannerar.core.ar.capability.ArSupport
import com.roomplannerar.core.ar.capability.DeviceCapabilityProfile
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ArEntryViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val checker = FakeChecker()
    private val connectivity = FakeConnectivity()
    private val denied = FakeFlag()
    private val acknowledged = FakeFlag()
    private val viewModel by lazy {
        ArEntryViewModel(checker, connectivity, CameraPermission(denied), acknowledged)
    }

    private val state get() = viewModel.uiState.value

    private val granted = CameraFacts(granted = true, rationale = false, blockedByPolicy = false)
    private val never = granted.copy(granted = false)
    private val deniedOnce = never.copy(rationale = true)

    private fun act(vararg actions: ArEntryAction) = actions.forEach(viewModel::onAction)

    private fun start(kind: GalleryItemKind = GalleryItemKind.Design) = act(ArEntryAction.Start(kind))

    private fun read(facts: CameraFacts) = act(ArEntryAction.CameraRead(facts))

    @Test
    fun arSessionSetup_NewDesignOpensTheArSession_skipsEveryStepThatIsMet() =
        runTest {
            viewModel.effects.test {
                start()
                assertEquals(ArEntryEffect.ReadCamera, awaitItem())
                read(granted)

                assertEquals(ArEntryEffect.OpenAr(GalleryItemKind.Design), awaitItem())
                assertEquals(ArEntryUiState.Busy, state)
                act(ArEntryAction.Shown)
                assertEquals(ArEntryUiState.Idle, state)
            }
        }

    @Test
    fun gallery_CreateActionsOnTheMainScreen_secondTapWhileStartingIsIgnored() =
        runTest {
            viewModel.effects.test {
                start()
                start(GalleryItemKind.Scan)
                // A system window over the app is not the AR screen.
                act(ArEntryAction.Shown)

                assertEquals(ArEntryEffect.ReadCamera, awaitItem())
                expectNoEvents()
                assertEquals(ArEntryUiState.Busy, state)
                assertEquals(1, checker.checks)
            }
        }

    @Test
    fun permissions_ExplanationPrecedesTheFirstSystemRequest_grantContinuesTheAction() =
        runTest {
            viewModel.effects.test {
                start(GalleryItemKind.Scan)
                awaitItem()
                read(never)
                assertEquals(ArEntryUiState.CameraExplanation, state)

                act(ArEntryAction.Continue, ArEntryAction.Continue)
                assertEquals(ArEntryEffect.RequestCamera, awaitItem())
                expectNoEvents()
                act(ArEntryAction.CameraResult(granted))

                assertEquals(ArEntryEffect.OpenAr(GalleryItemKind.Scan), awaitItem())
                // The profile is read again: the depth is known only with the camera.
                assertEquals(2, checker.checks)
            }
        }

    @Test
    fun permissions_RepeatedRequestAfterADenial_deniedTwiceThenSettingsDialog() {
        start()
        read(never)
        act(ArEntryAction.Continue, ArEntryAction.CameraResult(deniedOnce))
        assertEquals(ArEntryUiState.Idle, state)

        start()
        read(deniedOnce)
        assertEquals(ArEntryUiState.CameraExplanation, state)
        act(ArEntryAction.Continue, ArEntryAction.CameraResult(never))
        assertEquals(ArEntryUiState.Idle, state)

        start()
        read(never)
        assertEquals(ArEntryUiState.Camera(CameraDialog.Settings), state)
    }

    @Test
    fun permissions_DeniedPermissionOffersAWayToSettings_opensSettingsAndDoesNotContinue() =
        runTest {
            denied.set(true)
            viewModel.effects.test {
                start()
                awaitItem()
                read(never)
                act(ArEntryAction.OpenSettings)

                assertEquals(ArEntryEffect.OpenSettings, awaitItem())
                assertEquals(ArEntryUiState.Idle, state)
                act(ArEntryAction.Shown)
                expectNoEvents()
                act(ArEntryAction.SettingsNotOpened)
                assertEquals(ArEntryUiState.Camera(CameraDialog.SettingsNotOpened), state)
            }
        }

    @Test
    fun permissions_RepeatedRequestAfterADenial_refusedUnaskedOpensTheSettingsDialog() {
        // Denied in Settings: no rationale and no mark, the system answers at once.
        start()
        read(never)
        act(ArEntryAction.Continue, ArEntryAction.CameraResult(never, unasked = true))
        assertEquals(ArEntryUiState.Camera(CameraDialog.Settings), state)
        act(ArEntryAction.Cancel)

        start()
        read(never)
        assertEquals(ArEntryUiState.Camera(CameraDialog.Settings), state)
    }

    @Test
    fun permissions_PermissionStatusIsCheckedBeforeEveryAction_asksAgainAfterSettings() {
        denied.set(true)
        start()
        read(never)
        act(ArEntryAction.OpenSettings)

        // "Ask every time" chosen there: no rationale, and the system will ask.
        start()
        read(never)
        assertEquals(ArEntryUiState.CameraExplanation, state)
    }

    @Test
    fun permissions_PermissionBlockedByPolicyIsReportedWithoutSettings_blocksTheAction() {
        start()
        read(granted.copy(blockedByPolicy = true))

        assertEquals(ArEntryUiState.Camera(CameraDialog.BlockedByPolicy), state)
    }

    @Test
    fun onboarding_LowerAccuracyWarningBeforeTheFirstArSession_gotItRecordsAndOpens() =
        runTest {
            checker.profile = noDepth
            viewModel.effects.test {
                start()
                awaitItem()
                read(granted)
                assertEquals(ArEntryUiState.LowerAccuracyWarning, state)
                act(ArEntryAction.GotIt)

                assertEquals(ArEntryEffect.OpenAr(GalleryItemKind.Design), awaitItem())
                assertTrue(acknowledged.isSet())

                act(ArEntryAction.Shown)
                start(GalleryItemKind.Scan)
                awaitItem()
                read(granted)
                assertEquals(ArEntryEffect.OpenAr(GalleryItemKind.Scan), awaitItem())
            }
        }

    @Test
    fun deviceSupport_LowerAccuracyWarningEligibility_closedWithoutGotItShowsAgain() {
        checker.profile = noDepth
        start()
        read(granted)
        act(ArEntryAction.Cancel)

        assertEquals(ArEntryUiState.Idle, state)
        assertFalse(acknowledged.isSet())
        start()
        read(granted)
        assertEquals(ArEntryUiState.LowerAccuracyWarning, state)
    }

    private fun blocked(profile: DeviceCapabilityProfile): ArEntryUiState {
        checker.profile = profile
        start()
        return state.also { act(ArEntryAction.Cancel) }
    }

    @Test
    fun deviceSupport_OnDeviceArSupportDetection_everyProfileHasItsState() {
        val offline = DeviceCapabilityProfile(ArSupport.UNDETERMINED_OFFLINE)
        assertEquals(ArEntryUiState.Blocked(ArBlock.Offline), blocked(offline))
        checker.checks = 0
        val error = DeviceCapabilityProfile(ArSupport.UNDETERMINED_ERROR)
        assertEquals(ArEntryUiState.Blocked(ArBlock.CheckFailed), blocked(error))
        assertEquals("one automatic retry", 2, checker.checks)
        val unsupported = DeviceCapabilityProfile(ArSupport.UNSUPPORTED)
        assertEquals(ArEntryUiState.Blocked(ArBlock.Unsupported), blocked(unsupported))
    }

    @Test
    fun deviceSupport_ArcoreServicesInstallAndUpdateOnAndroid_missingServicesStopTheAction() {
        val missing = ready.copy(arServices = ArServicesState.NOT_INSTALLED)
        assertEquals(ArEntryUiState.Blocked(ArBlock.ServicesFailed), blocked(missing))
        connectivity.isOnline.value = false
        val outdated = ready.copy(arServices = ArServicesState.OUTDATED)
        assertEquals(ArEntryUiState.Blocked(ArBlock.ServicesOffline), blocked(outdated))
    }

    @Test
    fun deviceSupport_OnDeviceArSupportDetection_retryContinuesTheStartedAction() =
        runTest {
            checker.profile = DeviceCapabilityProfile(ArSupport.UNDETERMINED_OFFLINE)
            viewModel.effects.test {
                start(GalleryItemKind.Scan)
                checker.profile = ready
                act(ArEntryAction.Retry)
                assertEquals(ArEntryEffect.ReadCamera, awaitItem())
                read(granted)

                assertEquals(ArEntryEffect.OpenAr(GalleryItemKind.Scan), awaitItem())
            }
        }
}
