package com.roomplannerar.feature.arsession

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import com.roomplannerar.core.ar.session.ArSessionFactory
import com.roomplannerar.core.ar.session.FakeArSession
import com.roomplannerar.core.data.launch.BusyRegistry
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArSessionRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var shown by mutableStateOf(true)
    private var exits = 0
    private lateinit var view: View

    private fun show(savedState: SavedStateHandle = SavedStateHandle()) {
        val model = ArSessionViewModel(ArSessionFactory { FakeArSession() }, BusyRegistry(), savedState)
        composeRule.mainClock.autoAdvance = false // the spinner never stops
        composeRule.setContent {
            view = LocalView.current
            RoomPlannerTheme { if (shown) ArSessionRoute(onExit = { exits++ }, viewModel = model) }
        }
        composeRule.mainClock.advanceTimeByFrame()
    }

    @Test
    fun arSessionSetup_screenStaysOnDuringArDesignSessions_onlyWhileShown() {
        show()
        assertTrue(view.keepScreenOn)

        shown = false
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()

        assertFalse(view.keepScreenOn)
    }

    @Test
    fun arSessionSetup_exitBeforeTheSessionIsReady_cancelLeaves() {
        show()

        composeRule.onNodeWithText("Cancel").performClick()

        assertEquals(1, exits)
    }

    @Test
    fun arSessionSetup_backgroundingAndReturningToTheArSession_restoredProcessLeavesAtOnce() {
        show(SavedStateHandle(mapOf("opened" to true)))

        composeRule.onNodeWithText("Starting").assertDoesNotExist()
        assertEquals(1, exits)
    }
}
