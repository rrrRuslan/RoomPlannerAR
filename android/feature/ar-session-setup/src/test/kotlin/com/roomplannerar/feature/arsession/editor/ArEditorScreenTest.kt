package com.roomplannerar.feature.arsession.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.ar.placement.PlacementSurface
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.ar.session.ArTracking
import com.roomplannerar.core.ar.setup.SceneSetupState
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.feature.arsession.ArSessionScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class ArEditorScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val actions = mutableListOf<ArEditorAction>()
    private var state by mutableStateOf(ArEditorUiState())
    private var tracking by mutableStateOf(ArTracking.NORMAL)

    private fun show(
        first: ArEditorUiState = ArEditorUiState(),
        dark: Boolean = false,
        fontScale: Float = 1f,
        startView: ByteArray? = null,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        state = first
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            RoomPlannerTheme(darkTheme = dark) {
                ArSessionScreen(
                    uiState = ArSessionState.Running(tracking, SceneSetupState.ReadyForPlacement),
                    onAction = {},
                    editor = state,
                    onEditorAction = { actions += it },
                    startView = { startView },
                )
            }
        }
        // "Your scene is ready" goes first.
        settle(READY_MILLIS)
        settle()
    }

    private fun settle(millis: Long = SETTLE_MILLIS) {
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(millis)
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
    }

    private fun change(next: ArEditorUiState) {
        state = next
        settle()
    }

    private fun button(label: String) = composeRule.onNodeWithContentDescription(label)

    private fun text(value: String) = composeRule.onNodeWithText(value)

    private fun back() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun snapshot(name: String) = composeRule.onRoot().captureRoboImage("src/test/snapshots/$name.png")

    private val pending = ArEditorUiState(panel = EditorPanel.Pending(confirmReady = true))
    private val selected = ArEditorUiState(panel = EditorPanel.Selected)

    @Test
    fun arPlacement_editorActionPanel_panelWithoutAPendingOrSelectedModel() {
        show()

        text("Cancel").assertIsEnabled()
        button("Add item").assertIsEnabled()
        listOf("Take photo", "Record video").forEach { button(it).assertIsNotEnabled() }
        text("Save").assertIsNotEnabled()
        text("Save as Copy").assertDoesNotExist()
        snapshot("editor_idle")

        button("Add item").performClick()
        text("Cancel").performClick()
        assertEquals(listOf(ArEditorAction.AddItem, ArEditorAction.Cancel), actions)
    }

    @Test
    fun arPlacement_editorActionPanel_panelWhileAModelIsPending() {
        show(pending)

        text("Choose a spot, then tap the check mark").assertIsDisplayed()
        text("Cancel").assertIsNotEnabled()
        text("Save").assertIsNotEnabled()
        button("Replace item").assertIsNotEnabled()
        button("Take photo").assertDoesNotExist()
        button("Record video").assertDoesNotExist()
        snapshot("editor_pending")

        button("Remove item").performClick()
        button("Place item").performClick()
        assertEquals(listOf(ArEditorAction.Remove, ArEditorAction.Confirm), actions)
    }

    @Test
    fun arPlacement_editorActionPanel_panelWithASelectedModel() {
        show(selected)

        text("Cancel").assertIsNotEnabled()
        text("Save").assertIsNotEnabled()
        button("Replace item").assertIsNotEnabled()
        button("Take photo").assertDoesNotExist()
        snapshot("editor_selected")

        button("Delete item").performClick()
        button("Done").performClick()
        assertEquals(listOf(ArEditorAction.Delete, ArEditorAction.Done), actions)
    }

    @Test
    fun arPlacement_confirmPlacement_unavailableConfirmationTapped() {
        show(ArEditorUiState(panel = EditorPanel.Pending(confirmReady = false)))

        button("Place item").assertIsNotEnabled()
        snapshot("editor_pending_unready")
        button("Place item").performClick()

        assertEquals(listOf<ArEditorAction>(ArEditorAction.Confirm), actions)
    }

    @Test
    fun arPlacement_confirmPlacement_surfaceHintForFourSeconds() {
        val hint = EditorNotice(7, EditorMessage.NeedsSurface(PlacementSurface.WALL))
        show(pending)

        state = pending.copy(notice = hint)
        settle(SHORT_MILLIS)

        text("Point the camera at a wall").assertIsDisplayed()
        text("Choose a spot, then tap the check mark").assertDoesNotExist()
        snapshot("editor_surface_hint")
        assertTrue(actions.isEmpty())
        settle(NOTICE_MILLIS)
        assertEquals(listOf<ArEditorAction>(ArEditorAction.NoticeShown(7)), actions)
    }

    @Test
    fun arPlacement_addAModelFromTheCatalog_addingAndFailureMessages() {
        show(ArEditorUiState(addEnabled = false, adding = true))
        text("Adding item…").assertIsDisplayed()
        button("Add item").assertIsNotEnabled()
        text("Cancel").assertIsEnabled()
        snapshot("editor_adding")

        state = ArEditorUiState(notice = EditorNotice(1, EditorMessage.AddFailed))
        settle(SHORT_MILLIS)

        text("Couldn't add this item. Please try again.").assertIsDisplayed()
        snapshot("editor_add_failed")
    }

    @Test
    fun arPlacement_leaveTheEditor_discardDialog() {
        show(ArEditorUiState(discardDialog = true))

        text("Are you sure you want to discard all changes?").assertIsDisplayed()
        composeRule.onNode(isDialog()).captureRoboImage("src/test/snapshots/editor_discard_dialog.png")
        text("Discard").performClick()

        assertEquals(listOf<ArEditorAction>(ArEditorAction.Discard), actions)
    }

    @Test
    fun arPlacement_leaveTheEditor_discardDialogDarkWithTheLargestFont() {
        show(ArEditorUiState(discardDialog = true), dark = true, fontScale = 2f)

        text("Discard").assertIsDisplayed()
        composeRule.onNode(isDialog()).captureRoboImage("src/test/snapshots/editor_discard_dialog_dark_font.png")
    }

    @Test
    fun arPlacement_leaveTheEditor_systemBackFollowsTheTracking() {
        show(pending)
        back()
        tracking = ArTracking.EXCESSIVE_MOTION
        settle()
        back()

        assertEquals(listOf(ArEditorAction.Back, ArEditorAction.Cancel), actions)
    }

    @Test
    fun arSessionSetup_limitedTrackingInTheEditor_hidesTheEditorUntilItIsBack() {
        show(pending, startView = picture())

        tracking = ArTracking.EXCESSIVE_MOTION
        settle(SHORT_MILLIS)

        text("Slow down").assertIsDisplayed()
        button("Place item").assertDoesNotExist()
        text("Choose a spot, then tap the check mark").assertDoesNotExist()
        text("Return to your starting position").assertDoesNotExist()
        snapshot("editor_lost")
        text("Cancel").performClick()
        assertEquals(listOf<ArEditorAction>(ArEditorAction.Cancel), actions)

        settle(RESTORE_MILLIS)

        text("Return to your starting position").assertIsDisplayed()
        text("Slow down").assertDoesNotExist()
        snapshot("editor_lost_restore")

        tracking = ArTracking.NORMAL
        settle()
        settle()

        button("Place item").assertIsDisplayed()
        text("Return to your starting position").assertDoesNotExist()
    }

    @Test
    fun arSessionSetup_limitedTrackingInTheEditor_dialogOpenWhenTrackingIsLost() {
        show(ArEditorUiState(discardDialog = true))

        tracking = ArTracking.INSUFFICIENT_LIGHT
        settle()

        text("Discard").assertIsDisplayed()
    }

    @Test
    fun arPlacement_editorControlsAreAccessible_announcementsAndTouchTargets() {
        show(pending.copy(announcement = EditorAnnouncement.Pending("Oslo chair")))
        val announced = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)

        button("Oslo chair. Choose a spot, then tap the check mark").assert(announced)
        listOf("Remove item", "Place item", "Replace item").forEach {
            button(it).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        listOf("Cancel", "Save").forEach { text(it).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp) }

        change(pending.copy(announcement = EditorAnnouncement.DoesNotFit(PlacementSurface.CEILING)))

        button("Surface doesn't fit. Point the camera at the ceiling").assert(announced)
    }

    @Test
    fun arPlacement_editorControlsAreAccessible_largestFontInTwoRows() {
        show(pending, dark = true, fontScale = 2f)

        val circles = button("Place item").getUnclippedBoundsInRoot()
        assertTrue(text("Cancel").getUnclippedBoundsInRoot().top >= circles.bottom)
        text("Choose a spot, then tap the check mark").assertIsDisplayed()
        text("Save").assertIsDisplayed()
        snapshot("editor_pending_font_dark")
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun arPlacement_editorControlsAreAccessible_narrowScreenInTwoRows() {
        show()

        val circles = button("Add item").getUnclippedBoundsInRoot()
        assertTrue(text("Cancel").getUnclippedBoundsInRoot().top >= circles.bottom)
        snapshot("editor_idle_narrow")
    }

    @Test
    fun arPlacement_editorActionPanel_dark() {
        show(dark = true)

        snapshot("editor_idle_dark")
    }

    private fun tip(
        set: EditorTipSet,
        step: Int,
    ) = ArEditorUiState(
        panel = if (set == EditorTipSet.BASICS) EditorPanel.Idle else EditorPanel.Selected,
        tip = EditorTip(set, step),
    )

    @Test
    fun onboarding_editorBasicsTipsAreShownOnce_tipAtTheAddButton() {
        show(tip(EditorTipSet.BASICS, 0))

        text("Tap + to add a new furniture item").assertIsDisplayed()
        snapshot("editor_tip_add")
        text("Next").assertHeightIsAtLeast(48.dp).performClick()
        button("Add item").performClick()

        assertEquals(listOf(ArEditorAction.NextTip, ArEditorAction.AddItem), actions)
    }

    @Test
    fun onboarding_editorBasicsTipsAreShownOnce_lastTipHasStart() {
        show(tip(EditorTipSet.BASICS, 2), dark = true)

        text("Start").assertIsDisplayed()
        snapshot("editor_tip_media_dark")
    }

    @Test
    fun onboarding_modelEditingTipsAreShownOnce_tipAtTheTrashButton() {
        show(tip(EditorTipSet.EDITING, 0))

        text("Tap the trash icon to delete the item").assertIsDisplayed()
        snapshot("editor_tip_trash")
    }

    @Test
    fun onboarding_oneTimeScreensSupportLargeText_largestFontOnAnEditorTip() {
        show(tip(EditorTipSet.BASICS, 2), fontScale = 2f)

        text("Start").assertIsDisplayed()
        button("Add item").assertIsDisplayed()
        snapshot("editor_tip_font")
    }

    @Test
    fun arPlacement_editorActionPanel_messageAndTipLeaveThePanelAtTheBottom() {
        show()
        val alone = button("Add item").getUnclippedBoundsInRoot().top

        change(ArEditorUiState(adding = true))
        assertEquals(alone, button("Add item").getUnclippedBoundsInRoot().top)
        change(tip(EditorTipSet.BASICS, 0))
        assertEquals(alone, button("Add item").getUnclippedBoundsInRoot().top)
        change(pending.copy(tip = EditorTip(EditorTipSet.EDITING, 0)))

        assertEquals(alone, button("Place item").getUnclippedBoundsInRoot().top)
        text("Choose a spot, then tap the check mark").assertIsDisplayed()
        text("Next").assertIsDisplayed()
    }

    private fun picture(): ByteArray {
        val bitmap = Bitmap.createBitmap(PICTURE_WIDTH, PICTURE_HEIGHT, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.DKGRAY)
            drawRect(0f, PICTURE_HEIGHT / 2f, PICTURE_WIDTH.toFloat(), PICTURE_HEIGHT.toFloat(), Paint())
        }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private companion object {
        const val SETTLE_MILLIS = 1_200L
        const val SHORT_MILLIS = 300L
        const val READY_MILLIS = 3_000L
        const val NOTICE_MILLIS = 4_000L
        const val RESTORE_MILLIS = 10_000L
        const val PICTURE_WIDTH = 180
        const val PICTURE_HEIGHT = 320
    }
}
