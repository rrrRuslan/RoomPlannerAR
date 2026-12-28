package com.roomplannerar.feature.guide

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.roomplannerar.core.ar.capability.ArServicesState
import com.roomplannerar.core.ar.capability.ArSupport
import com.roomplannerar.core.ar.capability.DeviceCapabilityProfile
import com.roomplannerar.core.data.guide.GuideSection
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.data.launch.PartFailure
import com.roomplannerar.core.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GuideViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val environments = mutableListOf<GuideTestEnv>()

    @After
    fun close() = environments.forEach { it.close() }

    private fun env(snapshot: LaunchSnapshot? = guideSnapshot()) =
        GuideTestEnv(folder.root, snapshot).also { environments += it }

    private fun GuideUiState.sections() = (this as GuideUiState.Content).sections.map { it.section }

    private suspend fun ReceiveTurbine<GuideUiState>.latest(): GuideUiState {
        var state = awaitItem()
        while (state == GuideUiState.Starting) state = awaitItem()
        return state
    }

    @Test
    fun userGuide_scansSectionFollowsScansModeAvailability_androidWithArCoreEvenWithoutCurrentServices() =
        runTest {
            val env = env()
            env.profile = DeviceCapabilityProfile(ArSupport.SUPPORTED, ArServicesState.OUTDATED)
            env.viewModel().uiState.test {
                assertEquals(listOf(GuideSection.Designs, GuideSection.Scans), latest().sections())
            }
        }

    @Test
    fun userGuide_scansSectionFollowsScansModeAvailability_capabilityProfileCannotBeRead() =
        runTest {
            val env = env()
            env.profile = DeviceCapabilityProfile(ArSupport.UNDETERMINED_ERROR)
            val viewModel = env.viewModel()
            viewModel.uiState.test {
                assertEquals(listOf(GuideSection.Designs), latest().sections())
                assertEquals(null, viewModel.uiState.value.playerAt(topicId(3)))

                env.profile = DeviceCapabilityProfile(ArSupport.SUPPORTED)
                viewModel.onShown() // the menu is shown again

                assertEquals(listOf(GuideSection.Designs, GuideSection.Scans), awaitItem().sections())
                viewModel.onShown()
                assertEquals(2, env.checks) // confirmed: not read again
            }
        }

    @Test
    fun userGuide_guideMenuStates_emptyGuideAlsoWithOnlyScanTopicsOnAPhoneWithoutScans() =
        runTest {
            val env = env(guideSnapshot(listOf(topicJson(3, "Corner capture", section = "scans"))))
            env.profile = DeviceCapabilityProfile(ArSupport.UNSUPPORTED)
            env.viewModel().uiState.test { assertEquals(GuideUiState.Empty(), latest()) }
            env.data.snapshot.value = guideSnapshot(emptyList())
            env.profile = DeviceCapabilityProfile(ArSupport.SUPPORTED)
            env.viewModel().uiState.test { assertEquals(GuideUiState.Empty(), latest()) }
        }

    @Test
    fun userGuide_guideMenuStates_retryWithoutAConnectionStaysOfflineWithTheHint() =
        runTest {
            val env = env(guideSnapshot(null, PartFailure.Offline))
            env.connectivity.isOnline.value = false
            val viewModel = env.viewModel()
            viewModel.uiState.test {
                assertEquals(GuideUiState.Offline(), latest())
                viewModel.onAction(GuideAction.Retry)
                assertEquals(GuideUiState.Offline(stillOffline = true), awaitItem())
                assertEquals(0, env.data.refreshCount)

                env.data.snapshot.value = guideSnapshot()
                assertEquals(
                    2,
                    (awaitItem() as GuideUiState.Content)
                        .sections
                        .first()
                        .topics.size,
                )
            }
        }

    @Test
    fun userGuide_guideMenuStates_retryAfterAServerErrorWithoutAConnectionShowsOffline() =
        runTest {
            val env = env(guideSnapshot(null))
            val viewModel = env.viewModel()
            viewModel.uiState.test {
                assertEquals(GuideUiState.Error, latest())
                env.connectivity.isOnline.value = false
                viewModel.onAction(GuideAction.Retry)
                assertEquals(GuideUiState.Offline(stillOffline = true), awaitItem())
            }
        }

    @Test
    fun userGuide_guideMenuStates_retryAfterAServerErrorOfflineAsksTheLaunchDataAndLoadsLater() =
        runTest {
            val env = env(guideSnapshot(null))
            env.data.onRefresh = { env.data.snapshot.value = guideSnapshot(null, PartFailure.Offline) }
            val viewModel = env.viewModel()
            viewModel.uiState.test {
                assertEquals(GuideUiState.Error, latest())
                env.connectivity.isOnline.value = false
                viewModel.onAction(GuideAction.Retry)
                assertEquals(GuideUiState.Offline(stillOffline = true), awaitItem())
                assertEquals(1, env.data.refreshCount)

                env.data.snapshot.value = guideSnapshot()
                assertEquals(2, (awaitItem() as GuideUiState.Content).sections.size)
            }
        }

    @Test
    fun userGuide_guideMenuStates_retrySucceedsThroughTheLaunchData() =
        runTest {
            val env = env(guideSnapshot(null))
            env.data.onRefresh = { env.data.snapshot.value = guideSnapshot() }
            val viewModel = env.viewModel()
            viewModel.uiState.test {
                assertEquals(GuideUiState.Error, latest())
                viewModel.onAction(GuideAction.Retry)
                assertEquals(2, (awaitItem() as GuideUiState.Content).sections.size)
                assertEquals(1, env.data.refreshCount)
            }
        }

    @Test
    fun userGuide_guideMenuStates_contentRefreshedWhileTheMenuIsOpen() =
        runTest {
            val env = env()
            val viewModel = env.viewModel()
            viewModel.uiState.test {
                val opened = latest().playerAt(topicId(2))
                assertEquals(PlayerUiState(GuideSection.Designs, "Saving and restoring a design", 2, 2), opened)

                env.data.snapshot.value = guideSnapshot(listOf(topicJson(9, "New topic")))

                val titles = (awaitItem() as GuideUiState.Content).sections.flatMap { it.topics }.map { it.title }
                assertEquals(listOf("New topic"), titles)
            }
        }
}
