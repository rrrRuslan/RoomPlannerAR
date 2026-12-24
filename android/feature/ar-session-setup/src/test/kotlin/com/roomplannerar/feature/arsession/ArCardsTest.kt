package com.roomplannerar.feature.arsession

import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.session.TrackingLimitedReason
import com.roomplannerar.core.ar.session.TrackingState
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.core.designsystem.theme.Spacing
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
class ArCardsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(
        dark: Boolean = false,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        composeRule.mainClock.autoAdvance = false // the spinner and the animation never stop
        composeRule.setContent { RoomPlannerTheme(darkTheme = dark) { Surface { content() } } }
        composeRule.mainClock.advanceTimeBy(SETTLE_MILLIS)
        // The animation is parsed on a background thread.
        repeat(LOADING_STEPS) {
            Thread.sleep(LOADING_STEP_MILLIS)
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.mainClock.advanceTimeByFrame()
        }
    }

    private fun snapshot(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        show(dark, fontScale, content)
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    private fun card(
        card: ArCard,
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) = snapshot(name, dark, fontScale) {
        Box(Modifier.padding(Spacing.lg)) { ArHintCard(card, reduceMotion = true) }
    }

    @Test
    fun arSessionSetup_startPositionStep_card() = card(ArCard.StartPosition, "card_start_position")

    @Test
    fun arSessionSetup_startPositionStep_cardDark() =
        card(ArCard.StartPosition, "card_start_position_dark", dark = true)

    @Test
    fun arSessionSetup_startPositionStep_cardFont() =
        card(ArCard.StartPosition, "card_start_position_font", fontScale = 2f)

    @Test
    fun arSessionSetup_arSessionHintsAreAccessible_shortSpaceDropsThePicture() =
        snapshot("card_start_position_short", fontScale = 2f) {
            Box(Modifier.height(SHORT.dp).padding(Spacing.lg)) { ArHintCard(ArCard.StartPosition) }
        }

    @Test
    fun arSessionSetup_startPositionStep_instruction() = card(ArCard.Instruction, "card_instruction")

    @Test
    fun arSessionSetup_lookingAwayFromTheScanGrid_lookBack() = card(ArCard.LookAtScanned, "card_look_back")

    @Test
    fun arSessionSetup_lookingAwayFromTheScanGrid_offerRestart() =
        card(ArCard.OfferRestart, "card_offer_restart", dark = true)

    @Test
    fun arSessionSetup_surroundingsScanProgress_success() = card(ArCard.Success, "card_success")

    @Test
    fun arSessionSetup_surroundingsScanProgress_successDark() =
        card(ArCard.Success, "card_success_dark", dark = true)

    @Test
    fun arSessionSetup_readyForPlacementState_card() = card(ArCard.SceneReady, "card_scene_ready")

    @Test
    fun arSessionSetup_trackingGuidanceHints_slowDown() = card(ArCard.SlowDown, "card_slow_down")

    @Test
    fun arSessionSetup_trackingGuidanceHints_lights() = card(ArCard.TurnOnLights, "card_lights")

    @Test
    fun arSessionSetup_trackingGuidanceHints_detail() =
        card(ArCard.MoreDetail, "card_detail_font", fontScale = 2f)

    @Test
    fun arSessionSetup_trackingGuidanceHints_movePhone() = card(ArCard.MovePhone, "card_move_phone", dark = true)

    @Test
    fun arSessionSetup_trackingGuidanceHints_oneHintForEveryReason() {
        val hints = TrackingLimitedReason.entries.map { TrackingState.Limited(it).hint() }

        assertEquals(
            listOf(ArCard.MovePhone, ArCard.SlowDown, ArCard.TurnOnLights, ArCard.MoreDetail, ArCard.MovePhone),
            hints,
        )
        assertEquals(ArCard.MovePhone, TrackingState.NotTracking.hint())
        assertEquals(null, TrackingState.Tracking.hint())
    }

    @Test
    fun arSessionSetup_arSessionStartStates_starting() = snapshot("starting") { ArStartingScreen() }

    @Test
    fun arSessionSetup_arSessionStartStates_startingDark() =
        snapshot(
            "starting_dark",
            dark = true,
        ) { ArStartingScreen() }

    @Test
    fun arSessionSetup_arSessionStartStates_startingFont() =
        snapshot("starting_font", fontScale = 2f) { ArStartingScreen() }

    private fun failure(
        error: ArSessionError,
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) = snapshot(name, dark, fontScale) { ArFailureScreen(error, onRetry = {}, onClose = {}) }

    @Test
    fun arSessionSetup_arSessionStartStates_startError() =
        failure(ArSessionError.CAMERA_UNAVAILABLE, "failure_start")

    @Test
    fun arSessionSetup_arSessionFailure_stopped() = failure(ArSessionError.RUNTIME_FAILED, "failure_stopped")

    @Test
    fun arSessionSetup_arSessionFailure_stoppedDark() =
        failure(ArSessionError.RUNTIME_FAILED, "failure_stopped_dark", dark = true)

    @Test
    fun arSessionSetup_arSessionFailure_stoppedFont() =
        failure(ArSessionError.RUNTIME_FAILED, "failure_stopped_font", fontScale = 2f)

    @Test
    fun arSessionSetup_arSessionFailure_retryAndClose() {
        val pressed = mutableListOf<String>()
        show {
            ArFailureScreen(ArSessionError.UNKNOWN, onRetry = { pressed += "retry" }, onClose = { pressed += "close" })
        }

        composeRule.onNodeWithText("Retry").performClick()
        composeRule.onNodeWithText("Close").performClick()

        assertEquals(listOf("retry", "close"), pressed)
    }

    private companion object {
        const val SETTLE_MILLIS = 1_000L
        const val SHORT = 200
        const val LOADING_STEPS = 10
        const val LOADING_STEP_MILLIS = 30L
    }
}
