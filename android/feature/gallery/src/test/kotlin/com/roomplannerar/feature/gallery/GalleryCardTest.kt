package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.height
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35]) // Espresso input injection breaks on SDK 36+
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real pixels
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
    fun gallery_galleryItemCard_anotherPreviewDoesNotShowTheOldOne() {
        var path by mutableStateOf("first")
        val second = CompletableDeferred<ImageBitmap?>()
        val red = ImageBitmap(1, 1).also { Canvas(it).drawRect(0f, 0f, 1f, 1f, Paint().apply { color = Color.Red }) }
        composeRule.setContent {
            val loader = PreviewLoader { asked, _ -> if (asked == "first") red else second.await() }
            CompositionLocalProvider(LocalPreviewLoader provides loader) {
                RoomPlannerTheme { GalleryCard("Garage", "today", "Garage, today", path, Instant.EPOCH) }
            }
        }

        fun corner() =
            composeRule
                .onNodeWithContentDescription("Garage, today")
                .captureToImage()
                .toPixelMap()
                .let { it[it.width / 2, 4] }
        assertEquals(Color.Red, corner())

        path = "second"
        composeRule.waitForIdle()

        assertNotEquals(Color.Red, corner())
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

    @Test
    fun gallery_galleryAccessibility_selectedCardTellsItsState() {
        composeRule.setContent {
            RoomPlannerTheme {
                Column {
                    GalleryCard("Kitchen", "today", "Kitchen, today", null, Instant.EPOCH, selected = true)
                    GalleryGridCard("Hall", "today", "Hall, today", null, Instant.EPOCH, 100, selected = false)
                }
            }
        }

        fun state(value: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value)
        composeRule.onNodeWithContentDescription("Kitchen, today").assertIsOn().assert(state("Selected"))
        composeRule.onNodeWithContentDescription("Hall, today").assertIsOff().assert(state("Not selected"))
    }
}
