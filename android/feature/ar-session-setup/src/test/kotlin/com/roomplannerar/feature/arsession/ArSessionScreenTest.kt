package com.roomplannerar.feature.arsession

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.session.TrackingLimitedReason
import com.roomplannerar.core.ar.session.TrackingState
import com.roomplannerar.core.ar.setup.GridHint
import com.roomplannerar.core.ar.setup.SceneSetupState
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
class ArSessionScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val actions = mutableListOf<ArSessionAction>()
    private var state by mutableStateOf<ArSessionUiState>(ArSessionUiState.Starting)
    private lateinit var view: View

    private fun show(
        first: ArSessionUiState,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        state = first
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            view = LocalView.current
            RoomPlannerTheme(darkTheme = dark) { ArSessionScreen(state, { actions += it }) }
        }
        settle()
    }

    private fun change(next: ArSessionUiState) {
        state = next
        settle()
    }

    private fun settle(millis: Long = SETTLE_MILLIS) {
        // Each round lets the pending state reach the composition, then runs its animations and delays.
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(millis)
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
    }

    private fun running(
        setup: SceneSetupState,
        reason: TrackingLimitedReason? = null,
    ) = ArSessionUiState.Running(setup, reason?.let(TrackingState::Limited) ?: TrackingState.Tracking)

    private val start = SceneSetupState.StartPosition(actionsEnabled = true)

    private fun text(value: String) = composeRule.onNodeWithText(value)

    private fun press(label: String) {
        text(label).performClick()
        settle()
    }

    private fun snapshot(name: String) = composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")

    @Test
    fun arSessionSetup_arSessionStartStates_startingThenStartPosition() {
        show(ArSessionUiState.Starting)
        text("Starting").assertIsDisplayed()
        snapshot("screen_starting")

        change(running(start))

        text("Stand in the center of the room").assertIsDisplayed()
        text("Starting").assertDoesNotExist()
    }

    @Test
    fun arSessionSetup_startPositionStep_scanAndSkip() {
        show(running(start))
        press("Scan")
        press("Skip")
        press("Cancel")

        assertEquals(listOf(ArSessionAction.Scan, ArSessionAction.Skip, ArSessionAction.Cancel), actions)
        snapshot("screen_start_position")
    }

    @Test
    fun arSessionSetup_startPositionStep_waitsForTracking() {
        show(running(SceneSetupState.StartPosition(), TrackingLimitedReason.INITIALIZING))

        text("Move your phone slowly").assertIsDisplayed()
        text("Scan").assertIsNotEnabled()
        text("Skip").assertIsNotEnabled()
        text("Cancel").assertIsEnabled()
        snapshot("screen_no_tracking")
    }

    @Test
    fun arSessionSetup_surroundingsScanProgress_instructionThenPercent() {
        show(running(SceneSetupState.Instruction))
        text("Move your phone over the grid to scan the room").assertIsDisplayed()
        text("0%").assertIsDisplayed()
        text("Skip").assertDoesNotExist()

        change(running(SceneSetupState.Scanning(progressPercent = 55)))

        text("55%").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Scanning progress, 55 percent").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Scanning progress, 50 percent").assertExists()
        snapshot("screen_scanning")
    }

    @Test
    fun arSessionSetup_lookingAwayFromTheScanGrid_hintThenRestart() {
        show(running(SceneSetupState.Scanning(40, GridHint.LOOK_AT_SCANNED_AREA)))
        text("Look at the area you've already scanned").assertIsDisplayed()

        change(running(SceneSetupState.Scanning(40, GridHint.OFFER_RESTART)))
        text("Can't find the grid? Restart the scan.").assertIsDisplayed()
        snapshot("screen_restart")
        composeRule.onNodeWithContentDescription("Restart").performClick()
        settle()

        assertEquals(listOf(ArSessionAction.Restart), actions)
    }

    @Test
    fun arSessionSetup_surroundingsScanProgress_successWaitsForOk() {
        show(running(SceneSetupState.Completed))

        text("Success").assertIsDisplayed()
        snapshot("screen_success")
        press("OK")

        assertEquals(listOf(ArSessionAction.Ok), actions)
    }

    @Test
    fun arSessionSetup_readyForPlacementState_messageForThreeSeconds() {
        show(running(SceneSetupState.ReadyForPlacement))
        text("Your scene is ready").assertIsDisplayed()
        text("Cancel").assertDoesNotExist()
        snapshot("screen_ready")

        settle(READY_MILLIS)

        text("Your scene is ready").assertDoesNotExist()
        press("Close")
        assertEquals(listOf(ArSessionAction.Close), actions)
    }

    @Test
    fun arSessionSetup_trackingGuidanceHints_staysAtLeastASecond() {
        show(running(start))
        state = running(start, TrackingLimitedReason.EXCESSIVE_MOTION)
        settle(SHORT_MILLIS)
        text("Slow down").assertIsDisplayed()

        state = running(start)
        settle(SHORT_MILLIS)
        text("Slow down").assertIsDisplayed()

        settle()
        text("Slow down").assertDoesNotExist()
        text("Stand in the center of the room").assertIsDisplayed()
    }

    @Test
    fun arSessionSetup_arSessionHintsAreAccessible_sameHintIsNotReadTwiceInFiveSeconds() {
        val announced = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)
        val slow = running(start, TrackingLimitedReason.EXCESSIVE_MOTION)
        show(slow)
        text("Slow down").assert(announced)

        change(running(start))
        settle()
        change(slow)

        text("Slow down").assert(!announced)
    }

    @Test
    fun arSessionSetup_exitBeforeTheSessionIsReady_systemBack() {
        show(ArSessionUiState.Starting)
        back()
        change(running(start))
        back()
        change(ArSessionUiState.Failed(ArSessionError.RUNTIME_FAILED))
        back()
        change(running(SceneSetupState.ReadyForPlacement))
        back()

        assertEquals(
            listOf(ArSessionAction.Cancel, ArSessionAction.Cancel, ArSessionAction.Close, ArSessionAction.Close),
            actions,
        )
    }

    private fun back() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    @Test
    fun arSessionSetup_arSessionFailure_replacesTheCamera() {
        show(running(start))
        change(ArSessionUiState.Failed(ArSessionError.RUNTIME_FAILED))

        text("AR session stopped").assertIsDisplayed()
        press("Retry")

        assertEquals(listOf(ArSessionAction.Retry), actions)
    }

    @Test
    fun arSessionSetup_screenStaysOnDuringArDesignSessions_whileShown() {
        show(ArSessionUiState.Starting)

        assertTrue(view.keepScreenOn)
    }

    @Test
    fun arSessionSetup_arSessionHintsAreAccessible_dark() {
        show(running(SceneSetupState.StartPosition(), TrackingLimitedReason.INSUFFICIENT_LIGHT), dark = true)

        snapshot("screen_no_tracking_dark")
    }

    @Test
    fun arSessionSetup_arSessionHintsAreAccessible_largestFont() {
        show(running(start), fontScale = 2f)

        listOf("Cancel", "Scan", "Skip", "Stand in the center of the room").forEach { text(it).assertIsDisplayed() }
        snapshot("screen_start_position_font")
    }

    @Test
    fun arSessionSetup_arSessionHintsAreAccessible_largestFontWhileScanning() {
        show(running(SceneSetupState.Scanning(40, GridHint.OFFER_RESTART)), dark = true, fontScale = 2f)

        snapshot("screen_restart_font_dark")
    }

    private companion object {
        const val SETTLE_MILLIS = 1_200L
        const val SHORT_MILLIS = 300L
        const val READY_MILLIS = 3_000L
    }
}
