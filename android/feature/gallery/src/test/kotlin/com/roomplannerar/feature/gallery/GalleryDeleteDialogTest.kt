package com.roomplannerar.feature.gallery

import androidx.activity.ComponentDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import kotlinx.collections.immutable.toImmutableSet
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi") // Espresso input injection breaks on SDK 36+
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GalleryDeleteDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var deletion by mutableStateOf(DeletionState())
    private val actions = mutableListOf<GalleryAction>()

    private fun confirmation(
        count: Int,
        scope: DeleteScope,
        tab: GalleryTab = GalleryTab.Designs,
    ) = DeleteConfirmation(List(count) { "$it" }.toImmutableSet(), scope, tab)

    private fun show() {
        composeRule.setContent {
            val snackbar = SnackbarHostState()
            RoomPlannerTheme {
                GalleryDeletionHost(deletion, testFormats, snackbar, actions::add)
                SnackbarHost(snackbar)
            }
        }
    }

    @Test
    fun gallery_deleteConfirmation_dialogNamesTypeCountAndScope() {
        show()
        val message = "They will be permanently deleted and cannot be recovered."

        deletion = DeletionState(confirmation(2, DeleteScope.Selected, GalleryTab.Scans))
        composeRule.onNodeWithText("Delete 2 scans?").assertExists()
        composeRule.onNodeWithText(message).assertExists()
        composeRule.onNodeWithText("Delete").assertExists()

        deletion = DeletionState(confirmation(10, DeleteScope.All))
        composeRule.onNodeWithText("Delete all 10 designs?").assertExists()
        composeRule.onNodeWithText("Delete All").assertExists()

        deletion = DeletionState(confirmation(3, DeleteScope.Found))
        composeRule.onNodeWithText("Delete 3 found designs?").assertExists()
        composeRule.onNodeWithText("$message Items hidden by your search will be kept.").assertExists()

        deletion = DeletionState(confirmation(1, DeleteScope.All))
        composeRule.onNodeWithText("Delete 1 design?").assertExists()
        composeRule.onNodeWithText("It will be permanently deleted and cannot be recovered.").assertExists()
    }

    @Test
    fun gallery_galleryAccessibility_deleteDialogTitleIsAHeadingAndNotAlsoAWindowTitle() {
        deletion = DeletionState(confirmation(2, DeleteScope.Selected))
        show()

        composeRule.onNodeWithText("Delete 2 designs?").assert(isHeading())
        // TalkBack skips what repeats the title of a new window and starts at the message instead.
        composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle)).assertCountEquals(0)
    }

    @Test
    fun gallery_deleteConfirmation_cancelAndDelete() {
        deletion = DeletionState(confirmation(2, DeleteScope.Selected))
        show()

        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Delete").performClick()

        assertEquals(listOf<GalleryAction>(DeletionAction.Dismiss, DeletionAction.Confirm), actions)
    }

    @Test
    fun gallery_deleteConfirmation_onlyATapOutsideTheDialogDismisses() {
        deletion = DeletionState(confirmation(2, DeleteScope.Selected))
        show()
        // The scrim and the card are not elements for the screen reader: only the two actions can be activated.
        composeRule.onAllNodes(hasClickAction()).assertCountEquals(2)

        composeRule.onNodeWithText("Delete 2 designs?").performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals(emptyList<GalleryAction>(), actions)

        composeRule.onNode(isRoot() and hasAnyDescendant(isDialog())).performTouchInput { click(Offset(1f, 1f)) }
        composeRule.waitForIdle()
        assertEquals(listOf<GalleryAction>(DeletionAction.Dismiss), actions)
    }

    @Test
    fun gallery_deleteConfirmation_androidBackDismisses() {
        deletion = DeletionState(confirmation(2, DeleteScope.Selected))
        show()
        composeRule.waitForIdle()

        composeRule.runOnUiThread {
            (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        assertEquals(listOf<GalleryAction>(DeletionAction.Dismiss), actions)
    }

    @Test
    fun gallery_galleryUpdatesAfterDeletion_messageAboutWhatCouldNotBeDeleted() {
        deletion = DeletionState(failure = DeleteFailure(1, 1, GalleryTab.Scans))
        show()

        composeRule.onNodeWithText("1 scan could not be deleted").assertExists()
        composeRule.mainClock.advanceTimeBy(10_000)

        assertEquals(listOf<GalleryAction>(DeletionAction.FailureShown), actions)
    }

    @Test
    fun gallery_galleryUpdatesAfterDeletion_longDeletionShowsASpinner() {
        composeRule.mainClock.autoAdvance = false
        deletion = DeletionState(blocking = true)
        show()

        composeRule.onNode(isDialog()).assertExists()
        composeRule.onNodeWithContentDescription("Loading").assertExists()
    }

    private fun snapshot(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        composeRule.setContent {
            RoomPlannerTheme(darkTheme = dark) {
                GalleryDeleteDialogContent(confirmation(3, DeleteScope.Found), testFormats, {}, {})
            }
        }
        composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")
    }

    @Test
    fun gallery_deleteConfirmation_screen() = snapshot("gallery_delete_dialog")

    @Test
    fun gallery_deleteConfirmation_screenDark() = snapshot("gallery_delete_dialog_dark", dark = true)

    @Test
    fun gallery_galleryAccessibility_deleteDialogLargestFont() = snapshot("gallery_delete_dialog_font", fontScale = 2f)
}
