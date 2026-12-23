package com.roomplannerar.feature.gallery

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
import com.roomplannerar.core.data.gallery.DateGroup
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35]) // Espresso input injection breaks on SDK 36+
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text height
class GalleryCounterFocusTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var deletion by mutableStateOf(DeletionState())
    private val actions = mutableListOf<GalleryAction>()

    private fun showScrolledList() {
        val items = List(20) { GalleryItemUi("$it", "Room $it", testSavedAt) }.toImmutableList()
        val content =
            GalleryUiState.Content(
                sections = persistentListOf(GallerySectionUi(DateGroup.Older, items)),
                itemCount = items.size,
            )
        composeRule.setContent {
            RoomPlannerTheme {
                GalleryScreen(content, onAction = actions::add, formats = testFormats, deletion = deletion)
            }
        }
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(items.size)
        composeRule.onNodeWithText("20 items").assertDoesNotExist()
    }

    private fun finishDeletion() {
        deletion = DeletionState(finished = true)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
    }

    @Test
    fun gallery_galleryAccessibility_screenReaderGoesBackToTheCounterOfAScrolledList() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        shadowOf(context.getSystemService(AccessibilityManager::class.java)).setTouchExplorationEnabled(true)
        showScrolledList()

        finishDeletion()

        composeRule.onNodeWithText("20 items").assertIsDisplayed().assertIsFocused()
        assertEquals(listOf<GalleryAction>(DeletionAction.CounterFocused), actions)
    }

    @Test
    fun gallery_galleryAccessibility_counterFocusFrameIsAsHighAsItsText() {
        composeRule.setContent {
            RoomPlannerTheme {
                GalleryScreen(testContent, onAction = {}, formats = testFormats)
            }
        }

        // One line of bodySmall; the margin above it would add 16dp.
        val bounds = composeRule.onNodeWithText("2 items").getUnclippedBoundsInRoot()

        assertTrue("height ${bounds.height}", bounds.height < 24.dp)
    }

    @Test
    fun gallery_galleryAccessibility_withoutAScreenReaderTheScrolledListStays() {
        showScrolledList()

        finishDeletion()

        composeRule.onNodeWithText("20 items").assertDoesNotExist()
        assertEquals(listOf<GalleryAction>(DeletionAction.CounterFocused), actions)
    }
}
