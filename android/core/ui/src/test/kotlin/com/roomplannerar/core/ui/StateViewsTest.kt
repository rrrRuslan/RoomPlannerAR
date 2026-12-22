package com.roomplannerar.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7) // Espresso input injection breaks on SDK 36+
class StateViewsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun snapshot(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        composeRule.mainClock.autoAdvance = false // freeze the indeterminate progress animation
        composeRule.setContent {
            val density = LocalDensity.current
            RoomPlannerTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    @Test
    fun connectivity_FailedLoadsShowOfflineOrError_loadingLight() = snapshot("state_loading_light") { LoadingState() }

    @Test
    fun connectivity_FailedLoadsShowOfflineOrError_offlineLight() =
        snapshot("state_offline_light") {
            OfflineState(onRetry = {})
        }

    @Test
    fun connectivity_FailedLoadsShowOfflineOrError_offlineDark() =
        snapshot("state_offline_dark", dark = true) {
            OfflineState(onRetry = {})
        }

    @Test
    fun connectivity_FailedLoadsShowOfflineOrError_offlineStillOffline() =
        snapshot("state_offline_still_offline") { OfflineState(onRetry = {}, stillOffline = true) }

    @Test
    fun connectivity_FailedLoadsShowOfflineOrError_errorLight() =
        snapshot(
            "state_error_light",
        ) { ErrorState(onRetry = {}) }

    @Test
    fun connectivity_FailedLoadsShowOfflineOrError_errorDark() =
        snapshot("state_error_dark", dark = true) {
            ErrorState(onRetry = {})
        }

    @Test
    fun connectivity_FailedLoadsShowOfflineOrError_offlineLargestFontScrolls() =
        snapshot("state_offline_font200", fontScale = 2f) { OfflineState(onRetry = {}, stillOffline = true) }

    @Test
    fun connectivity_FailedLoadsShowOfflineOrError_errorLargestFontDark() =
        snapshot("state_error_font200_dark", dark = true, fontScale = 2f) { ErrorState(onRetry = {}) }

    @Test
    fun connectivity_FailedLoadsShowOfflineOrError_retryTapCallsBackAndOfflineStaysWithFeedback() {
        var retries = 0
        var stillOffline by mutableStateOf(false)
        composeRule.setContent {
            RoomPlannerTheme {
                OfflineState(onRetry = {
                    retries++
                    stillOffline = true
                }, stillOffline = stillOffline)
            }
        }
        composeRule.onNodeWithText("No internet connection").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        assertEquals(1, retries)
        composeRule.onNodeWithText("No internet connection").assertIsDisplayed() // state stays
        composeRule
            .onNodeWithText(
                "Still no internet connection. Check your connection and try again.",
            ).assertIsDisplayed()
    }
}
