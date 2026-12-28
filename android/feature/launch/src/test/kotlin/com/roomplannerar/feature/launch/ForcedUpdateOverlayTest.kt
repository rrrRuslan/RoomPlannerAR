package com.roomplannerar.feature.launch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.roomplannerar.core.data.launch.ForcedUpdateMonitor
import com.roomplannerar.core.data.launch.LaunchDataLoader
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.data.launch.PartSlot
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.network.launch.LaunchPart
import com.roomplannerar.core.testing.MainDispatcherRule
import com.roomplannerar.core.ui.banner.BannerKind
import com.roomplannerar.core.ui.banner.ConnectionBannerHost
import com.roomplannerar.core.ui.banner.LocalTopBannerInset
import com.roomplannerar.core.ui.banner.PublishTopBannerInset
import com.roomplannerar.core.ui.banner.TopBannerInsetState
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ForcedUpdateOverlayTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val mainRule = MainDispatcherRule()

    @Test
    fun appLaunch_cachedLaunchDataIsRefreshedInSession_forcedUpdateAppearsOverTheScreenAndBlocksIt() {
        var blocking by mutableStateOf(false)
        var underneath = 0
        var updates = 0
        composeRule.setContent {
            RoomPlannerTheme {
                ForcedUpdateGateContent(blocking, { updates++ }, SnackbarHostState(), Modifier.fillMaxSize()) {
                    Text("Home", Modifier.clickable { underneath++ })
                }
            }
        }
        composeRule.onNodeWithText("Home").performClick()
        assertEquals(1, underneath) // not blocked yet
        blocking = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Update required").assertIsDisplayed()
        composeRule.onNodeWithText("Update").performClick()
        assertEquals(1, updates)
        blocking = false // a fresh configuration lifts it
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onNodeWithText("Update required").assertDoesNotExistCompat()
    }

    @Test
    fun appLaunch_cachedLaunchDataIsRefreshedInSession_screenReaderAndKeyboardReachOnlyTheUpdateScreen() {
        var blocking by mutableStateOf(false)
        composeRule.setContent {
            RoomPlannerTheme {
                ForcedUpdateGateContent(blocking, {}, SnackbarHostState(), Modifier.fillMaxSize()) {
                    Column {
                        Text("Home", Modifier.clickable { })
                        Text("Settings", Modifier.clickable { })
                    }
                }
            }
        }
        composeRule.onAllNodes(hasClickAction()).assertCountEquals(2)
        blocking = true
        composeRule.waitForIdle()
        // Only the update button is left: nothing below is exposed to accessibility services.
        composeRule.onAllNodes(hasClickAction()).assertCountEquals(1)
        composeRule.onNodeWithText("Home").assertDoesNotExist()
        composeRule.onNodeWithText("Settings").assertDoesNotExist()
        composeRule.onNodeWithText("Update required").assertIsDisplayed()
        composeRule.onNode(hasText("Update") and hasClickAction()).assertHasClickAction()
        blocking = false
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onAllNodes(hasClickAction()).assertCountEquals(2)
        composeRule.onNodeWithText("Home").assertIsDisplayed()
    }

    @Test
    fun appLaunch_cachedLaunchDataIsRefreshedInSession_updateScreenTakesTheFocusWhenItAppears() {
        var blocking by mutableStateOf(false)
        composeRule.setContent {
            RoomPlannerTheme {
                ForcedUpdateGateContent(blocking, {}, SnackbarHostState(), Modifier.fillMaxSize()) {
                    Text("Home", Modifier.clickable { })
                }
            }
        }
        blocking = true
        composeRule.waitForIdle()
        composeRule.onNode(isFocused()).assertExists() // the update screen, not the content below
    }

    @Test
    fun appLaunch_forcedUpdateBlocksTheApp_bannerIgnoresTheTopBarOfTheCoveredScreen() {
        val insets = TopBannerInsetState()
        var blocking by mutableStateOf(false)
        composeRule.setContent {
            RoomPlannerTheme {
                CompositionLocalProvider(LocalTopBannerInset provides insets) {
                    ForcedUpdateGateContent(blocking, {}, SnackbarHostState(), Modifier.fillMaxSize()) {
                        PublishTopBannerInset(inset = 56.dp) // the covered screen has a top bar, like the gallery
                        Text("Home")
                    }
                }
                ConnectionBannerHost(kind = BannerKind.Lost, insets = insets, safeTop = 24.dp, reduceMotion = true)
            }
        }
        composeRule.waitForIdle()
        assertEquals(56.dp, insets.inset)
        blocking = true
        composeRule.waitForIdle()
        assertEquals(0.dp, insets.inset)
        // The content of the update screen starts below the banner.
        val titleTop = composeRule.onNodeWithText("Update required").getUnclippedBoundsInRoot().top
        assertTrue(insets.bannerBottom > 0.dp && titleTop >= insets.bannerBottom)
        blocking = false
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()
        assertEquals(56.dp, insets.inset)
    }

    @Test
    fun appLaunch_updateActionOpensTheStorePage_midSessionUpdateOpensTheStoreOrShowsTheMessage() {
        val config = """{"clients":{"androidNative":{"minVersion":"2.0.0"}}}""".toByteArray()
        val snapshot = LaunchSnapshot(mapOf(LaunchPart.ClientConfig to PartSlot(config, null, true, null)))
        val loader = mockk<LaunchDataLoader> { every { this@mockk.snapshot } returns MutableStateFlow(snapshot) }
        val monitor = mockk<ForcedUpdateMonitor> { every { blocking } returns MutableStateFlow(true) }
        val opened = mutableListOf<String>()
        val works = booleanArrayOf(false)
        val vm =
            ForcedUpdateViewModel(monitor, loader) { url ->
                opened += url
                works[0]
            }
        vm.onUpdate()
        assertEquals(2, opened.size) // market link, then the web page
        assertTrue(vm.blocking.value)
    }

    @Test
    fun appLaunch_forcedUpdateBlocksTheApp_theContentBelowStopsAndGoesOnWhenLifted() {
        var blocking by mutableStateOf(false)
        val seen = mutableListOf<String>()
        var built = 0
        composeRule.setContent {
            RoomPlannerTheme {
                ForcedUpdateGateContent(blocking, {}, SnackbarHostState(), Modifier.fillMaxSize()) {
                    remember { ++built }
                    // As in the app: the destinations of the navigator follow the lifecycle above it.
                    NavHost(rememberNavController(), startDestination = "home") {
                        composable("home") {
                            LifecycleStartEffect(Unit) {
                                seen += "start"
                                onStopOrDispose { seen += "stop" }
                            }
                            Text("Home")
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(listOf("start"), seen)

        blocking = true
        composeRule.waitForIdle()
        assertEquals(listOf("start", "stop"), seen)

        blocking = false
        composeRule.waitForIdle()
        assertEquals(listOf("start", "stop", "start"), seen)
        assertEquals(1, built)
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertDoesNotExistCompat() = assertDoesNotExist()
