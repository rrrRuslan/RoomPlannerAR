package com.roomplannerar.feature.gallery

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import kotlin.math.abs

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

    @Test
    fun gallery_galleryItemCard_placeholderOnlyWithoutAReadablePreview() {
        var path by mutableStateOf<String?>(null)
        showCards { path }

        // A row through the middle of the preview is one colour, up to dithering of the shade, without the icon.
        fun hasIcon(
            description: String,
            previewCentre: (width: Int, height: Int) -> Int,
        ): Boolean {
            val pixels = pixelsOf(description)
            val y = previewCentre(pixels.width, pixels.height)
            val range = y - pixels.width / 20..y + pixels.width / 20
            return range.any {
                val middle = pixels[pixels.width / 2, it]
                val side = pixels[pixels.width / 6, it]
                abs(middle.red - side.red) + abs(middle.green - side.green) + abs(middle.blue - side.blue) > 0.1f
            }
        }

        fun icons() = hasIcon("list") { _, height -> height / 4 } to hasIcon("grid") { width, _ -> width / 2 }

        for ((shown, expected) in listOf(null to true, "broken" to true, "readable" to false)) {
            path = shown
            composeRule.waitForIdle()
            assertEquals("preview $shown", expected to expected, icons())
        }
    }

    @Test
    fun gallery_galleryItemCard_longNameIsCut() {
        var name by mutableStateOf("Living room with a sofa ".repeat(10))
        showCards(name = { name }) { null }
        val list = pixelsOf("list").buffer.copyOf()
        val grid = pixelsOf("grid").buffer.copyOf()

        // What does not fit is not drawn: a longer end changes nothing.
        name += "and two bookcases by the window"
        composeRule.waitForIdle()

        assertArrayEquals(list, pixelsOf("list").buffer)
        assertArrayEquals(grid, pixelsOf("grid").buffer)
    }

    private fun pixelsOf(description: String) =
        composeRule.onNodeWithContentDescription(description).captureToImage().toPixelMap()

    /** A list card and a grid tile, described as "list" and "grid". */
    private fun showCards(
        name: () -> String = { "Garage" },
        path: () -> String?,
    ) {
        val picture =
            ImageBitmap(
                1,
                1,
            ).also { Canvas(it).drawRect(0f, 0f, 1f, 1f, Paint().apply { color = Color.Red }) }
        composeRule.setContent {
            val loader = PreviewLoader { asked, _ -> picture.takeIf { asked == "readable" } }
            CompositionLocalProvider(LocalPreviewLoader provides loader) {
                RoomPlannerTheme {
                    Column(Modifier.width(150.dp)) {
                        GalleryCard(name(), "today", "list", path(), Instant.EPOCH)
                        GalleryGridCard(name(), "today", "grid", path(), Instant.EPOCH, 100)
                    }
                }
            }
        }
    }
}
