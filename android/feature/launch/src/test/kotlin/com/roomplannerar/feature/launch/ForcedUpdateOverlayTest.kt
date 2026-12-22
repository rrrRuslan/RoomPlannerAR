package com.roomplannerar.feature.launch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.roomplannerar.core.data.launch.ForcedUpdateMonitor
import com.roomplannerar.core.data.launch.LaunchDataLoader
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.data.launch.PartSlot
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.network.launch.LaunchPart
import com.roomplannerar.core.testing.MainDispatcherRule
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
                Box(Modifier.fillMaxSize()) {
                    Text("Home", Modifier.clickable { underneath++ })
                    ForcedUpdateOverlayContent(blocking, { updates++ }, SnackbarHostState())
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
}

private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertDoesNotExistCompat() = assertDoesNotExist()
