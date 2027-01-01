package com.roomplannerar.feature.arsession

import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.currentComposer
import androidx.compose.runtime.tooling.CompositionData
import androidx.compose.runtime.tooling.CompositionGroup
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieCompositionResult
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.session.ArTracking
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
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class ArCardsTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** The slot tables of the composition: they hold the loading result of each animation. */
    private val compositions = mutableSetOf<CompositionData>()

    private fun show(
        dark: Boolean = false,
        fontScale: Float = 1f,
        animations: Int = 0,
        content: @Composable () -> Unit,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        composeRule.mainClock.autoAdvance = false // the spinner and the animation never stop
        composeRule.setContent {
            compositions += currentComposer.compositionData
            RoomPlannerTheme(darkTheme = dark) { Surface { content() } }
        }
        composeRule.mainClock.advanceTimeBy(SETTLE_MILLIS)
        awaitAnimations(animations)
        repeat(SETTLE_FRAMES) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.mainClock.advanceTimeByFrame()
        }
    }

    /**
     * An animation file is parsed on a background thread, however long that takes on a busy machine: a snapshot taken
     * before has no picture.
     */
    private fun awaitAnimations(count: Int) {
        if (count == 0) return
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(LOADING_TIMEOUT_SECONDS)
        while (loadedAnimations() < count) {
            check(System.nanoTime() < deadline) {
                "${loadedAnimations()} of $count animations loaded in $LOADING_TIMEOUT_SECONDS s"
            }
            Thread.sleep(LOADING_POLL_MILLIS)
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.mainClock.advanceTimeByFrame()
        }
    }

    private fun loadedAnimations(): Int =
        composeRule.runOnIdle {
            compositions
                .flatMap { it.compositionGroups }
                .flatMap { it.data() }
                .count { ((it as? State<*>)?.value as? LottieCompositionResult)?.isSuccess == true }
        }

    private fun CompositionGroup.data(): List<Any?> = data.toList() + compositionGroups.flatMap { it.data() }

    private fun snapshot(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
        animations: Int = 0,
        content: @Composable () -> Unit,
    ) {
        show(dark, fontScale, animations, content)
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    private fun card(
        card: ArCard,
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) = snapshot(name, dark, fontScale, animations = if (card.image == null && card.picture != Picture.None) 1 else 0) {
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
        assertEquals(
            listOf(null, ArCard.MovePhone, ArCard.SlowDown, ArCard.TurnOnLights, ArCard.MoreDetail),
            ArTracking.entries.map { it.hint() },
        )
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
        const val SETTLE_FRAMES = 10
        const val LOADING_TIMEOUT_SECONDS = 30L
        const val LOADING_POLL_MILLIS = 10L
    }
}
