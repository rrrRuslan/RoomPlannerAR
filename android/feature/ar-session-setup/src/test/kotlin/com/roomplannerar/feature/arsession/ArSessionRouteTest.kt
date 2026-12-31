package com.roomplannerar.feature.arsession

import android.content.res.Configuration
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.view.WindowCompat
import androidx.lifecycle.SavedStateHandle
import com.roomplannerar.core.ar.session.ArSessionFactory
import com.roomplannerar.core.ar.session.FakeArSession
import com.roomplannerar.core.ar.setup.SceneSetupState
import com.roomplannerar.core.data.launch.BusyRegistry
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArSessionRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var shown by mutableStateOf(true)
    private var exits = 0
    private lateinit var view: View
    private var fontScale = 0f

    private lateinit var model: ArSessionViewModel

    private fun show(savedState: SavedStateHandle = SavedStateHandle()) {
        model = ArSessionViewModel(ArSessionFactory { FakeArSession() }, BusyRegistry(), savedState) {}
        composeRule.mainClock.autoAdvance = false // the spinner never stops
        composeRule.setContent {
            view = LocalView.current
            fontScale = LocalDensity.current.fontScale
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

    private fun lightStatusBar() =
        WindowCompat.getInsetsController(composeRule.activity.window, view).isAppearanceLightStatusBars

    @Test
    fun arSessionSetup_arSessionStartStates_statusBarIconsFollowTheThemeAfterExit() {
        show()
        composeRule.runOnUiThread { (model.session as FakeArSession).emit(SceneSetupState.Instruction) }
        composeRule.mainClock.advanceTimeBy(TRANSITION_MILLIS)
        assertFalse(lightStatusBar())

        RuntimeEnvironment.setQualifiers("+night")
        shown = false
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()

        // Not the light theme's dark icons that were there on entry.
        assertFalse(lightStatusBar())
    }

    @Test
    fun arSessionSetup_arSessionStartStates_statusBarIconsStayLightAfterAFontChange() {
        show()
        composeRule.runOnUiThread { (model.session as FakeArSession).emit(SceneSetupState.Instruction) }
        composeRule.mainClock.advanceTimeBy(TRANSITION_MILLIS)
        assertFalse(lightStatusBar())

        // What MainActivity does when the configuration changes and it is not recreated.
        composeRule.runOnUiThread {
            val activity = composeRule.activity
            val changed = Configuration(activity.resources.configuration).apply { fontScale = LARGE_FONT_SCALE }
            // RuntimeEnvironment does not reach the resources of a running activity.
            @Suppress("DEPRECATION")
            activity.resources.updateConfiguration(changed, activity.resources.displayMetrics)
            activity.onConfigurationChanged(changed)
            activity.enableEdgeToEdge()
            view.dispatchConfigurationChanged(changed)
        }
        composeRule.mainClock.advanceTimeBy(TRANSITION_MILLIS)
        composeRule.waitForIdle()

        assertEquals(LARGE_FONT_SCALE, fontScale, 0f)
        assertFalse(lightStatusBar())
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

    private companion object {
        const val TRANSITION_MILLIS = 1_000L
        const val LARGE_FONT_SCALE = 2f
    }
}
