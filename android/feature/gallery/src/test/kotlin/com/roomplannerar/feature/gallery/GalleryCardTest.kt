package com.roomplannerar.feature.gallery

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.height
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35]) // Espresso input injection breaks on SDK 36+
class GalleryCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val loadedPaths = mutableListOf<String>()

    private fun show(previewPath: String?) {
        composeRule.setContent {
            val loader =
                PreviewLoader { path, _ ->
                    loadedPaths += path
                    if (path == "broken") null else ImageBitmap(1, 1)
                }
            CompositionLocalProvider(LocalPreviewLoader provides loader) {
                RoomPlannerTheme {
                    GalleryCard("Garage", "today", "Garage, today", previewPath, Instant.EPOCH)
                }
            }
        }
    }

    @Test
    fun gallery_galleryItemCard_isOneNodeOfTheMinimumHeight() {
        show(previewPath = null)

        val bounds = composeRule.onNodeWithContentDescription("Garage, today").getUnclippedBoundsInRoot()

        assertEquals(CardMinHeight.value, bounds.height.value, 1f)
    }

    @Test
    fun gallery_galleryItemCard_unreadablePreviewKeepsTheCard() {
        show(previewPath = "broken")

        composeRule.onNodeWithContentDescription("Garage, today").assertExists()
        assertEquals(listOf("broken"), loadedPaths)
    }
}
