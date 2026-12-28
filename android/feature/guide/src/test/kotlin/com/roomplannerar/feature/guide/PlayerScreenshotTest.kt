package com.roomplannerar.feature.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SETTLE_MILLIS = 500L
private const val TALL = 384f / 848f
private const val WIDE = 16f / 9f
private const val NARROW = "w360dp-h800dp-xhdpi"

/** The player in its states. The video is a flat rectangle of its proportions: the library draws the real one. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7) // Espresso input injection breaks on SDK 36+
@OptIn(ExperimentalRoborazziApi::class)
class PlayerScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val playing = VideoUiState(hasFrame = true, playing = true, started = true, controlsShown = true)

    private fun player(
        name: String,
        video: VideoUiState,
        dark: Boolean = false,
        proportions: Float? = TALL,
        state: PlayerUiState = samplePlayer,
        fontScale: Float = 1f,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        composeRule.mainClock.autoAdvance = false // freeze the spinner
        composeRule.setContent {
            RoomPlannerTheme(darkTheme = dark) {
                Surface {
                    PlayerScreen(state.copy(video = video), onAction = {}, video = { modifier ->
                        if (video.hasFrame && proportions != null) {
                            Box(modifier, contentAlignment = Alignment.Center) {
                                Box(
                                    Modifier
                                        .aspectRatio(proportions, matchHeightConstraintsFirst = proportions < 1f)
                                        .background(Color(0xFF5B7C99)),
                                )
                            }
                        }
                    })
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(SETTLE_MILLIS)
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    @Test
    fun userGuide_guideVideoPlayback_start() = player("player_start", VideoUiState())

    @Test
    fun userGuide_guideVideoPlayback_playingWithControls() = player("player_playing", playing)

    @Test
    fun userGuide_guideVideoPlayback_playingDark() = player("player_playing_dark", playing, dark = true)

    @Test
    fun userGuide_guideVideoPlayback_paused() =
        player("player_paused", VideoUiState(hasFrame = true, started = true), proportions = WIDE)

    @Test
    fun userGuide_guideVideoPlayback_slowNetwork() =
        player("player_buffering", playing.copy(controlsShown = false, buffering = true))

    @Test
    fun userGuide_guideVideoAdvancesToTheNextTopic_lastTopicEnds() =
        player(
            "player_last",
            VideoUiState(hasFrame = true, started = true, ended = true),
            state = samplePlayer.copy(current = 2, target = 2),
        )

    @Test
    fun userGuide_guideVideoLoadFailures_offline() =
        player("player_offline", VideoUiState(failure = VideoFailure.Offline(stillOffline = true)))

    @Test
    fun userGuide_guideVideoLoadFailures_errorDark() =
        player("player_error_dark", VideoUiState(failure = VideoFailure.Error), dark = true)

    @Test
    @Config(qualifiers = NARROW)
    fun userGuide_guideScreensAreAccessible_largestFontInThePlayer() =
        player(
            "player_360_font",
            VideoUiState(failure = VideoFailure.Offline()),
            state =
                samplePlayer.copy(
                    topics = persistentListOf(TopicUi("menu", "Model Categories Menu Operations")),
                    current = 0,
                    target = 0,
                ),
            fontScale = 2f,
        )
}
