package com.roomplannerar.feature.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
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
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SETTLE_MILLIS = 500L
private const val PORTRAIT = 384f / 848f

private val playing = VideoUiState(hasFrame = true, playing = true, started = true, controlsShown = true)

/** The states of the table of `onboarding-and-consent.md`, section 5. */
private val States =
    mapOf(
        "loading" to VideoUiState(),
        "first_frame" to VideoUiState(hasFrame = true),
        "playing" to playing,
        "paused" to VideoUiState(hasFrame = true, started = true),
        "buffering" to playing.copy(controlsShown = false, buffering = true),
        "ended" to VideoUiState(hasFrame = true, started = true, ended = true),
        "offline" to VideoUiState(failure = VideoFailure.Offline()),
        "error" to VideoUiState(failure = VideoFailure.Error),
    )

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7) // Espresso input injection breaks on SDK 36+
@OptIn(ExperimentalRoborazziApi::class)
class IntroVideoScreenshotTest(
    private val name: String,
) {
    @get:Rule
    val composeRule = createComposeRule()

    private fun capture(
        file: String,
        dark: Boolean,
    ) {
        val video = States.getValue(name)
        val state =
            samplePlayer.copy(
                topics = persistentListOf(TopicUi("first", "Placing your first model")),
                current = 0,
                target = 0,
                video = video,
            )
        composeRule.mainClock.autoAdvance = false // freeze the spinner
        composeRule.setContent {
            RoomPlannerTheme(darkTheme = dark) {
                IntroVideoScreen(state, {}, {}, video = { modifier ->
                    if (video.hasFrame) {
                        Box(modifier, contentAlignment = Alignment.Center) {
                            Box(
                                Modifier
                                    .aspectRatio(PORTRAIT, matchHeightConstraintsFirst = true)
                                    .background(Color(0xFF5B7C99)),
                            )
                        }
                    }
                })
            }
        }
        composeRule.mainClock.advanceTimeBy(SETTLE_MILLIS)
        composeRule.onRoot().captureRoboImage("src/test/snapshots/intro_video_$file.png")
    }

    @Test
    fun onboarding_introVideoDuringOnboarding_light() = capture(name, dark = false)

    @Test
    fun onboarding_introVideoDuringOnboarding_dark() = capture("${name}_dark", dark = true)

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun onboarding_oneTimeScreensSupportLargeText_introVideo() {
        RuntimeEnvironment.setFontScale(2f)
        capture("${name}_320_font", dark = false)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun names() = States.keys.toList()
    }
}
