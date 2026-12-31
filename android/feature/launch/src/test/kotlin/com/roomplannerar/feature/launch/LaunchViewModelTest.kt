package com.roomplannerar.feature.launch

import app.cash.turbine.test
import com.roomplannerar.core.data.connectivity.ConnectionBannerController
import com.roomplannerar.core.data.connectivity.ManualRetryDecision
import com.roomplannerar.core.data.connectivity.ManualRetryPolicy
import com.roomplannerar.core.data.launch.AppVersion
import com.roomplannerar.core.data.launch.FirstLaunchStore
import com.roomplannerar.core.data.launch.InstalledVersion
import com.roomplannerar.core.data.launch.LaterRecord
import com.roomplannerar.core.data.launch.LaunchClock
import com.roomplannerar.core.data.launch.LaunchDataLoader
import com.roomplannerar.core.data.launch.LaunchSession
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.data.launch.PartFailure
import com.roomplannerar.core.data.launch.PartSlot
import com.roomplannerar.core.data.launch.PostLaunchTarget
import com.roomplannerar.core.data.launch.StoreLinks
import com.roomplannerar.core.data.launch.UpdateLaterStore
import com.roomplannerar.core.network.launch.LaunchPart
import com.roomplannerar.core.testing.MainDispatcherRule
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val ID = "123e4567-e89b-12d3-a456-426614174000"

class LaunchViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val attemptActive = MutableStateFlow(true)
    private val snapshot = MutableStateFlow<LaunchSnapshot?>(null)
    private val loader =
        mockk<LaunchDataLoader>(relaxed = true) {
            every { this@mockk.attemptActive } returns this@LaunchViewModelTest.attemptActive
            every { this@mockk.snapshot } returns this@LaunchViewModelTest.snapshot
        }
    private val session = LaunchSession()
    private val banner = mockk<ConnectionBannerController>(relaxed = true)
    private val retry = mockk<ManualRetryPolicy>()
    private val opened = mutableListOf<String>()
    private var storeWorks = true
    private var firstDone = false
    private var routed = 0
    private var nextTarget: PostLaunchTarget = PostLaunchTarget.Home
    private var later: LaterRecord? = null
    private var installedVersion: AppVersion? = AppVersion(1, 0, 0)

    private val firstStore =
        object : FirstLaunchStore {
            override fun isDone() = firstDone

            override fun markDone() {
                firstDone = true
            }
        }
    private val laterStore =
        object : UpdateLaterStore {
            override fun read() = later

            override fun write(record: LaterRecord) {
                later = record
            }
        }

    private fun viewModel(io: kotlinx.coroutines.CoroutineDispatcher = mainRule.dispatcher) =
        LaunchViewModel(
            loader,
            session,
            firstStore,
            laterStore,
            object : InstalledVersion {
                override val version = installedVersion
            },
            {
                routed++
                nextTarget
            },
            retry,
            banner,
            { url ->
                opened += url
                storeWorks
            },
            object : LaunchClock {
                override fun nanoTime() = 0L

                override fun currentTimeMillis() = 5_000L
            },
            io,
        )

    private fun body(part: LaunchPart, config: String? = null): ByteArray =
        when (part) {
            LaunchPart.ClientConfig -> config ?: """{"clients":{}}"""
            LaunchPart.Menu -> """{"rooms":[],"categories":[]}"""
            LaunchPart.Models -> """{"models":[{"id":"$ID"}]}"""
            LaunchPart.Tags -> """{"tagTypes":[],"tags":[]}"""
            LaunchPart.Guide -> """{"topics":[]}"""
        }.toByteArray()

    private fun loaded(
        config: String? = null,
        fresh: Boolean = true,
    ) = LaunchSnapshot(LaunchPart.entries.associateWith { PartSlot(body(it, config), null, fresh, null) })

    private fun failed(failure: PartFailure) =
        LaunchSnapshot(LaunchPart.entries.associateWith { PartSlot(null, null, false, failure) })

    private fun androidNative(
        min: String? = null,
        recommended: String? = null,
        store: String? = null,
    ): String {
        val fields =
            listOfNotNull(
                min?.let { """"minVersion":"$it"""" },
                recommended?.let { """"recommendedVersion":"$it"""" },
                store?.let { """"storeUrl":"$it"""" },
            )
        return """{"clients":{"androidNative":{${fields.joinToString(",")}}}}"""
    }

    private fun finishSplash(vm: LaunchViewModel, fullyPlayed: Boolean = true) =
        vm.onAction(LaunchAction.SplashFinished(fullyPlayed))

    @Test
    fun appLaunch_brandedSplashOnColdStart_firstLaunchIsMarkedDoneOnlyAfterTheFullPlay() {
        val vm = viewModel()
        assertEquals(LaunchUiState.Splash(firstLaunch = true), vm.uiState.value)
        finishSplash(vm, fullyPlayed = false)
        assertFalse(firstDone)
    }

    @Test
    fun appLaunch_brandedSplashOnColdStart_interruptedFirstSplashStaysUnskippable() {
        val first = viewModel()
        finishSplash(first, fullyPlayed = false) // the first splash was interrupted (for example the app was killed)
        assertFalse(firstDone)
        // A new view model (a new process): the first launch again, so no skip action and a tap does nothing.
        val second = viewModel()
        assertEquals(LaunchUiState.Splash(firstLaunch = true), second.uiState.value)
    }

    @Test
    fun appLaunch_brandedSplashOnColdStart_completePlayEndsTheFirstLaunch() {
        val vm = viewModel()
        finishSplash(vm)
        assertTrue(firstDone)
        assertEquals(LaunchUiState.Splash(firstLaunch = false), viewModel().uiState.value)
    }

    @Test
    fun appLaunch_brandedSplashOnColdStart_connectionBannerIsHiddenDuringTheSplashOnly() {
        val vm = viewModel()
        verify { banner.setSuppressed(true) }
        finishSplash(vm)
        verify { banner.setSuppressed(false) }
    }

    @Test
    fun appLaunch_launchLoadingState_loadingIsShownWhenTheAttemptOutlivesTheSplash() {
        val vm = viewModel()
        finishSplash(vm)
        assertEquals(LaunchUiState.Loading, vm.uiState.value)
    }

    @Test
    fun appLaunch_launchLoadingState_dataReadyByTheEndOfTheSplashSkipsTheLoadingScreen() =
        runTest {
            val vm = viewModel()
            snapshot.value = loaded()
            attemptActive.value = false
            vm.events.test {
                finishSplash(vm)
                assertEquals(LaunchEvent.Finished(PostLaunchTarget.Home), awaitItem())
                // The session is not completed yet: the screen would be removed before it handles the event.
                assertFalse(session.completed.value)
                vm.onFinishHandled()
            }
            assertTrue(session.completed.value)
        }

    @Test
    fun appLaunch_launchErrorStateWithoutCachedCatalog_continueGoesOnAndRetryStartsANewAttempt() =
        runTest {
            val vm = viewModel()
            snapshot.value = failed(PartFailure.Server)
            attemptActive.value = false
            finishSplash(vm)
            assertEquals(LaunchUiState.Error, vm.uiState.value)
            every { retry.onManualRetry() } returns ManualRetryDecision.Proceed
            vm.onAction(LaunchAction.Retry)
            coVerify(exactly = 1) { loader.refresh() }
            vm.events.test {
                vm.onAction(LaunchAction.Continue)
                assertEquals(LaunchEvent.Finished(PostLaunchTarget.Home), awaitItem())
            }
        }

    @Test
    fun appLaunch_launchOfflineStateWithoutCachedCatalog_retryWhileStillOfflineKeepsTheScreenWithFeedback() =
        runTest {
            val vm = viewModel()
            snapshot.value = failed(PartFailure.Offline)
            attemptActive.value = false
            finishSplash(vm)
            every { retry.onManualRetry() } returns ManualRetryDecision.StillOffline
            vm.events.test {
                vm.onAction(LaunchAction.Retry)
                assertEquals(LaunchEvent.StillOffline, awaitItem())
                assertEquals(LaunchUiState.Offline(retrying = true), vm.uiState.value)
                advanceTimeBy(601)
                assertEquals(LaunchUiState.Offline(retrying = false), vm.uiState.value)
            }
            coVerify(exactly = 0) { loader.refresh() } // no request, no hang
        }

    @Test
    fun appLaunch_launchOfflineStateWithoutCachedCatalog_quickRepeatedRetryKeepsTheFeedbackForItsFullTime() =
        runTest {
            val vm = viewModel()
            snapshot.value = failed(PartFailure.Offline)
            attemptActive.value = false
            finishSplash(vm)
            every { retry.onManualRetry() } returns ManualRetryDecision.StillOffline
            vm.events.test {
                vm.onAction(LaunchAction.Retry)
                assertEquals(LaunchEvent.StillOffline, awaitItem())
                advanceTimeBy(400)
                vm.onAction(LaunchAction.Retry)
                assertEquals(LaunchEvent.StillOffline, awaitItem())
                advanceTimeBy(300) // 700 ms after the first press, 300 after the second
                assertEquals(LaunchUiState.Offline(retrying = true), vm.uiState.value)
                advanceTimeBy(400)
                assertEquals(LaunchUiState.Offline(retrying = false), vm.uiState.value)
            }
        }

    @Test
    fun appLaunch_launchOfflineStateWithoutCachedCatalog_automaticRetryShowsLoadingThenTheResult() {
        val vm = viewModel()
        snapshot.value = failed(PartFailure.Offline)
        attemptActive.value = false
        finishSplash(vm)
        assertEquals(LaunchUiState.Offline(false), vm.uiState.value)
        attemptActive.value = true // the reconnect attempt started by the coordinator
        assertEquals(LaunchUiState.Loading, vm.uiState.value)
        snapshot.value = failed(PartFailure.Server) // and it failed with a server error
        attemptActive.value = false
        assertEquals(LaunchUiState.Error, vm.uiState.value)
    }

    @Test
    fun appLaunch_forcedUpdateBlocksTheApp_versionBelowMinimumBlocksAndUpdateOpensTheStore() {
        val vm = viewModel()
        snapshot.value = loaded(androidNative(min = "2.0.0"))
        attemptActive.value = false
        finishSplash(vm)
        assertEquals(LaunchUiState.ForcedUpdate, vm.uiState.value)
        vm.onAction(LaunchAction.Update)
        assertEquals(listOf(StoreLinks.MARKET), opened) // the first working default page
    }

    @Test
    fun appLaunch_launchRouting_forcedUpdatePrecedesOnboarding() {
        nextTarget = PostLaunchTarget.Consent(PostLaunchTarget.Onboarding)
        val vm = viewModel()
        snapshot.value = loaded(androidNative(min = "2.0.0"))
        attemptActive.value = false
        finishSplash(vm)
        assertEquals(LaunchUiState.ForcedUpdate, vm.uiState.value)
        assertEquals(0, routed) // neither consent nor onboarding is chosen
    }

    @Test
    fun appLaunch_launchRouting_firstLaunchWithoutCatalogContinuesToOnboarding() =
        runTest {
            nextTarget = PostLaunchTarget.Consent(PostLaunchTarget.Onboarding)
            val vm = viewModel()
            snapshot.value = failed(PartFailure.Offline)
            attemptActive.value = false
            finishSplash(vm)
            vm.events.test {
                vm.onAction(LaunchAction.Continue)
                assertEquals(LaunchEvent.Finished(nextTarget), awaitItem())
            }
        }

    @Test
    fun appLaunch_updateActionOpensTheStorePage_webFallbackThenMessageWhenNothingOpens() =
        runTest {
            val vm = viewModel()
            snapshot.value = loaded(androidNative(min = "2.0.0", store = StoreLinks.WEB))
            attemptActive.value = false
            finishSplash(vm)
            storeWorks = false
            vm.events.test {
                vm.onAction(LaunchAction.Update)
                assertEquals(LaunchEvent.StoreNotOpened, awaitItem())
            }
            assertEquals(listOf(StoreLinks.WEB, StoreLinks.MARKET), opened) // allowed config link first, then defaults
            assertEquals(LaunchUiState.ForcedUpdate, vm.uiState.value) // the screen stays
        }

    @Test
    fun appLaunch_forcedUpdateBlocksTheApp_freshConfigurationLiftsACachedForcedUpdateWithoutTheSoftDialog() =
        runTest {
            val vm = viewModel()
            snapshot.value = loaded(androidNative(min = "2.0.0"), fresh = false)
            attemptActive.value = false
            finishSplash(vm)
            assertEquals(LaunchUiState.ForcedUpdate, vm.uiState.value)
            vm.events.test {
                // The refresh brings a fresh configuration that no longer requires the update but recommends one.
                snapshot.value = loaded(androidNative(min = "1.0.0", recommended = "3.0.0"))
                assertEquals(LaunchEvent.Finished(PostLaunchTarget.Home), awaitItem())
            }
        }

    @Test
    fun appLaunch_softUpdateCanBePostponed_laterStoresTheVersionAndContinuesTheLaunch() =
        runTest {
            val vm = viewModel()
            snapshot.value = loaded(androidNative(recommended = "1.2.0"))
            attemptActive.value = false
            finishSplash(vm)
            assertEquals(LaunchUiState.SoftUpdate, vm.uiState.value)
            vm.events.test {
                vm.onAction(LaunchAction.Later) // also the action of the Android back button
                assertEquals(LaunchEvent.Finished(PostLaunchTarget.Home), awaitItem())
            }
            assertEquals(LaterRecord("1.2.0", 5_000L), later)
        }

    @Test
    fun appLaunch_softUpdateCanBePostponed_updateOpensTheStoreAndKeepsTheDialog() {
        val vm = viewModel()
        snapshot.value = loaded(androidNative(recommended = "1.2.0"))
        attemptActive.value = false
        finishSplash(vm)
        vm.onAction(LaunchAction.Update)
        assertEquals(LaunchUiState.SoftUpdate, vm.uiState.value)
        assertEquals(null, later) // "Update" never writes the "Later" record
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_postponedVersionShowsNoDialogOnTheNextLaunch() =
        runTest {
            later = LaterRecord("1.2.0", 1_000L)
            val vm = viewModel()
            snapshot.value = loaded(androidNative(recommended = "1.2.0"))
            attemptActive.value = false
            vm.events.test {
                finishSplash(vm)
                assertEquals(LaunchEvent.Finished(PostLaunchTarget.Home), awaitItem())
            }
        }

    @Test
    fun appLaunch_brandedSplashOnColdStart_theMarkerIsReadOffTheMainThreadAndATapCannotSkipBeforeThat() =
        runTest {
            firstDone = true // a repeat launch: the splash may be skipped once this is known
            val io = StandardTestDispatcher(testScheduler)
            val vm = viewModel(io)
            // Not read yet: treated as the first launch (no skip action) and the launch does not go on.
            assertEquals(LaunchUiState.Splash(firstLaunch = true), vm.uiState.value)
            finishSplash(vm)
            assertEquals(LaunchUiState.Splash(firstLaunch = true), vm.uiState.value)
            runCurrent()
            assertEquals(LaunchUiState.Loading, vm.uiState.value) // the finished splash is taken into account now
        }

    @Test
    fun appLaunch_brandedSplashOnColdStart_repeatLaunchShowsTheSkippableSplashOnceTheMarkerIsRead() =
        runTest {
            firstDone = true
            val io = StandardTestDispatcher(testScheduler)
            val vm = viewModel(io)
            runCurrent()
            assertEquals(LaunchUiState.Splash(firstLaunch = false), vm.uiState.value)
        }

    @Test
    fun appLaunch_launchLoadingState_theViewModelStopsObservingWhenTheLaunchEnds() =
        runTest {
            val vm = viewModel()
            snapshot.value = loaded()
            attemptActive.value = false
            vm.events.test {
                finishSplash(vm)
                assertEquals(LaunchEvent.Finished(PostLaunchTarget.Home), awaitItem())
            }
            val state = vm.uiState.value
            attemptActive.value = true // would show the loading screen again if the steps were still recomputed
            snapshot.value = null
            assertEquals(state, vm.uiState.value)
            verify { banner.setSuppressed(false) }
        }
}
