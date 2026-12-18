package com.roomplannerar.feature.gallery

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** One snapshot per screen state. Baselines: `./gradlew recordRoborazziDebug`, check: `verifyRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7) // Espresso input injection breaks on SDK 36+
class GalleryScreenScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun snapshot(name: String, state: GalleryUiState) {
        composeRule.mainClock.autoAdvance = false // freeze the indeterminate progress animation
        composeRule.setContent {
            RoomPlannerTheme(darkTheme = false) { GalleryScreen(uiState = state, onAction = {}) }
        }
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    @Test
    fun skeleton_gallerySample_loading() = snapshot("gallery_loading", GalleryUiState.Loading)

    @Test
    fun skeleton_gallerySample_empty() = snapshot("gallery_empty", GalleryUiState.Empty)

    @Test
    fun skeleton_gallerySample_content() =
        snapshot(
            "gallery_content",
            GalleryUiState.Content(
                persistentListOf(GalleryItemUi("1", "Living room"), GalleryItemUi("2", "Bedroom")),
            ),
        )

    @Test
    fun skeleton_gallerySample_storageError() = snapshot("gallery_error", GalleryUiState.Error)

    @Test
    fun gallery_contentLoading_refreshFailedKeepsContent() =
        snapshot(
            "gallery_refresh_failed",
            GalleryUiState.Content(
                persistentListOf(GalleryItemUi("1", "Living room"), GalleryItemUi("2", "Bedroom")),
                refreshFailed = true,
            ),
        )
}
