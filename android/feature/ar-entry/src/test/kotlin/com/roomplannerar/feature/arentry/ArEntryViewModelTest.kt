package com.roomplannerar.feature.arentry

import android.app.Activity
import app.cash.turbine.test
import com.roomplannerar.core.ar.capability.ArServicesInstallResult
import com.roomplannerar.core.ar.capability.ArServicesState
import com.roomplannerar.core.ar.capability.ArSupport
import com.roomplannerar.core.ar.capability.DepthSupport
import com.roomplannerar.core.ar.capability.DeviceCapabilityProfile
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.testing.MainDispatcherRule
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
    private val installer = FakeInstaller()
    private val activity = mockk<Activity>()
    private val denied = FakeFlag()
    private val refused = FakeFlag()
    private val acknowledged = FakeFlag()
    private val viewModel by lazy {
        ArEntryViewModel(checker, installer, CameraPermission(denied, refused), acknowledged)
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
                assertEquals(ArEntryUiState.Opening, state)
                // Too late to cancel: the AR screen is on its way.
                act(ArEntryAction.Cancel)
                assertEquals(ArEntryUiState.Opening, state)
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
        act(ArEntryAction.Continue, ArEntryAction.CameraResult(never, answerMillis = 0))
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

    @Test
    fun arSessionSetup_exitBeforeTheSessionIsReady_backDuringTheDeviceCheckDropsTheAction() =
        runTest {
            val pending = CompletableDeferred<Unit>()
            checker.pending = pending
            viewModel.effects.test {
                start()
                assertEquals(ArEntryUiState.Busy, state)

                act(ArEntryAction.Cancel)
                pending.complete(Unit)

                assertEquals(ArEntryUiState.Idle, state)
                expectNoEvents()
            }
        }

    @Test
    fun permissions_RepeatedRequestAfterADenial_onlyAnAnswerFasterThanAPersonLeadsToSettings() {
        fun answer(millis: Long): ArEntryUiState {
            start()
            read(never)
            act(ArEntryAction.Continue, ArEntryAction.CameraResult(never, answerMillis = millis))
            return state.also { act(ArEntryAction.Cancel) }
        }

        assertEquals(ArEntryUiState.Idle, answer(500))
        refused.set(false)
        assertEquals(ArEntryUiState.Camera(CameraDialog.Settings), answer(499))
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

    private val missing = ready.copy(arServices = ArServicesState.NOT_INSTALLED)

    /** What the screen does while the state is Installing. */
    private suspend fun install() = viewModel.installServices(activity)

    @Test
    fun deviceSupport_ArcoreServicesInstallAndUpdateOnAndroid_readyContinuesTheStartedAction() =
        runTest {
            checker.profile = ready.copy(arServices = ArServicesState.OUTDATED)
            viewModel.effects.test {
                start(GalleryItemKind.Scan)
                assertEquals(ArEntryUiState.Installing(), state)
                checker.profile = ready
                install()
                assertEquals(ArEntryEffect.ReadCamera, awaitItem())
                read(granted)

                assertEquals(ArEntryEffect.OpenAr(GalleryItemKind.Scan), awaitItem())
                assertEquals(1, installer.calls)
            }
        }

    @Test
    fun deviceSupport_ArcoreServicesInstallAndUpdateOnAndroid_everyResultHasItsState() =
        runTest {
            checker.profile = missing
            val outcomes =
                mapOf(
                    ArServicesInstallResult.DECLINED to ArEntryUiState.ServicesDeclined,
                    ArServicesInstallResult.FAILED to ArEntryUiState.Blocked(ArBlock.ServicesFailed),
                    ArServicesInstallResult.OFFLINE to ArEntryUiState.Blocked(ArBlock.ServicesOffline),
                )
            outcomes.forEach { (result, expected) ->
                installer.result = result
                start()
                install()
                assertEquals(expected, state)
                act(ArEntryAction.Cancel)
                assertEquals(ArEntryUiState.Idle, state)
            }
        }

    @Test
    fun deviceSupport_ArcoreServicesInstallAndUpdateOnAndroid_retryInstallsAgain() =
        runTest {
            checker.profile = missing
            installer.result = ArServicesInstallResult.OFFLINE
            start()
            install()

            act(ArEntryAction.Retry)
            assertEquals(ArEntryUiState.Installing(ArBlock.ServicesOffline), state)
            install()

            assertEquals(2, installer.calls)
            assertEquals(ArEntryUiState.Blocked(ArBlock.ServicesOffline), state)
        }

    @Test
    fun deviceSupport_ArcoreServicesInstallAndUpdateOnAndroid_stillMissingAfterReadyIsAnError() =
        runTest {
            checker.profile = missing
            start()
            install()

            assertEquals(ArEntryUiState.Blocked(ArBlock.ServicesFailed), state)
            assertEquals(1, installer.calls)
        }

    @Test
    fun deviceSupport_ArcoreServicesInstallAndUpdateOnAndroid_recreationDoesNotInstallTwice() =
        runTest {
            checker.profile = missing
            installer.pending = CompletableDeferred()
            start()
            val first = launch(UnconfinedTestDispatcher(testScheduler)) { install() }
            first.cancel() // the activity is destroyed

            checker.profile = ready
            viewModel.effects.test {
                install()
                assertEquals(ArEntryEffect.ReadCamera, awaitItem())
            }
            assertEquals(1, installer.calls)
        }

    @Test
    fun deviceSupport_ArcoreServicesInstallAndUpdateOnAndroid_recreationWithoutServicesEndsTheAction() =
        runTest {
            checker.profile = missing
            installer.pending = CompletableDeferred()
            start()
            val first = launch(UnconfinedTestDispatcher(testScheduler)) { install() }
            first.cancel()

            install()

            assertEquals(ArEntryUiState.ServicesDeclined, state)
            assertEquals(1, installer.calls)
        }

    /** A request that was shown, and ended without the access and without a rationale. */
    private fun closeTheRequest() {
        start()
        read(never)
        act(ArEntryAction.Continue, ArEntryAction.CameraResult(never))
    }

    @Test
    fun permissions_RepeatedRequestAfterADenial_secondRefusalInARowOffersSettings() {
        closeTheRequest()
        assertEquals("one closed request is not a denial", ArEntryUiState.Idle, state)

        closeTheRequest()
        assertEquals(ArEntryUiState.Camera(CameraDialog.Settings), state)
        assertFalse(denied.isSet())
        act(ArEntryAction.Cancel)
        start()
        read(never)
        assertEquals(ArEntryUiState.CameraExplanation, state)
    }

    @Test
    fun permissions_RepeatedRequestAfterADenial_refusalsAreCountedAnew() {
        // After a grant, an answer with a rationale and "Open Settings".
        val resets =
            listOf<() -> Unit>(
                {
                    start()
                    read(granted)
                    act(ArEntryAction.Shown)
                },
                {
                    start()
                    read(deniedOnce)
                    act(ArEntryAction.Cancel)
                    denied.set(false)
                },
                {
                    denied.set(true)
                    start()
                    read(never)
                    act(ArEntryAction.OpenSettings)
                },
            )
        resets.forEach { reset ->
            closeTheRequest()
            reset()
            closeTheRequest()
            assertEquals(ArEntryUiState.Idle, state)
            refused.set(false)
        }
    }

    @Test
    fun deviceSupport_LowerAccuracyWarningEligibility_unknownDepthOpensWithoutAWarning() {
        checker.profile = ready.copy(depth = DepthSupport.UNKNOWN)
        start()
        read(granted)

        assertEquals(ArEntryUiState.Opening, state)
        assertFalse(acknowledged.isSet())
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
