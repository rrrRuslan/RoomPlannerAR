package com.roomplannerar.feature.arsession.editor

import com.roomplannerar.core.ar.placement.ArPlacementMode
import com.roomplannerar.core.ar.placement.PlacementSurface
import com.roomplannerar.core.ar.placement.ReticleState
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.ar.session.ArTracking
import com.roomplannerar.core.ar.session.FakeArSession
import com.roomplannerar.core.ar.setup.SceneSetupState
import com.roomplannerar.core.data.catalog.CatalogModel
import com.roomplannerar.core.data.catalog.ModelFileSpec
import com.roomplannerar.core.data.catalog.Placement
import com.roomplannerar.core.data.catalog.ReadyModel
import com.roomplannerar.core.data.catalog.Surface
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class ArEditorTest {
    private val session = FakeArSession()
    private val placement = session.placement
    private val logs = mutableListOf<String>()
    private lateinit var editor: ArEditor
    private val basicsDone = MemoryFlag()
    private val editingDone = MemoryFlag(writable = false)
    private val state get() = editor.uiState.value

    private fun chair(surface: Surface = Surface.Floor) =
        ReadyModel(
            CatalogModel(
                id = "chair",
                name = "Oslo chair",
                version = 3,
                categoryId = "chairs",
                tagIds = emptySet(),
                previewUrl = null,
                placement = Placement(surface, canHoldItems = false, canBePlacedOnItem = false),
                file = ModelFileSpec("https://example.com/chair.glb", 1, "0"),
            ),
            version = 2,
            file = File("chair.glb"),
        )

    private fun editorTest(body: suspend TestScope.() -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            session.emit(SceneSetupState.ReadyForPlacement)
            editor = editor()
            body()
        }

    private fun TestScope.editor() =
        ArEditor(session, backgroundScope, { logs += it }, tipsStore(basicsDone, editingDone))

    private fun basics(step: Int) = EditorTip(EditorTipSet.BASICS, step)

    private fun editing(step: Int) = EditorTip(EditorTipSet.EDITING, step)

    private fun next() = editor.onAction(ArEditorAction.NextTip)

    private fun pending(reticle: ReticleState = ReticleState.UNSUITABLE) {
        editor.insert(chair())
        placement.finishLoading()
        placement.aim(reticle)
    }

    private fun place() {
        pending(ReticleState.READY)
        editor.onAction(ArEditorAction.Confirm)
    }

    @Test
    fun arPlacement_addAModelFromTheCatalog_catalogModelIsPendingAtTheReticle() =
        editorTest {
            editor.onAction(ArEditorAction.AddItem)
            assertTrue(state.catalogOpen)

            editor.insert(chair(Surface.Wall))
            editor.onAction(ArEditorAction.CatalogClosed)

            val mode = placement.state.value.mode as ArPlacementMode.Loading
            assertEquals(PlacementSurface.WALL, mode.model.surface)
            assertEquals(File("chair.glb"), mode.model.file)
            assertFalse(state.catalogOpen)
            assertFalse(state.addEnabled)

            placement.finishLoading()

            assertEquals(EditorPanel.Pending(confirmReady = false), state.panel)
            assertEquals(EditorAnnouncement.Pending("Oslo chair"), state.announcement)
        }

    @Test
    fun arPlacement_addAModelFromTheCatalog_slowFileShowsAdding() =
        editorTest {
            editor.insert(chair())
            advanceTimeBy(300)
            assertFalse(state.adding)

            advanceTimeBy(1)
            runCurrent()

            assertTrue(state.adding)
            placement.finishLoading()
            assertFalse(state.adding)
        }

    @Test
    fun arPlacement_addAModelFromTheCatalog_modelCannotBeShown() =
        editorTest {
            editor.insert(chair())

            placement.failLoading()

            assertEquals(EditorPanel.Idle, state.panel)
            assertTrue(state.addEnabled)
            assertEquals(EditorMessage.AddFailed, state.notice?.message)
            assertEquals(listOf("model_show_failed model_id=chair version=2 error=not_shown"), logs)

            editor.onAction(ArEditorAction.NoticeShown(checkNotNull(state.notice).id))
            assertNull(state.notice)
        }

    @Test
    fun arPlacement_confirmPlacement_unavailableConfirmationTapped() =
        editorTest {
            editor.insert(chair(Surface.Wall))
            placement.finishLoading()
            placement.aim(ReticleState.SUITABLE)

            editor.onAction(ArEditorAction.Confirm)

            assertEquals(EditorMessage.NeedsSurface(PlacementSurface.WALL), state.notice?.message)
            assertTrue(
                placement.state.value.items
                    .isEmpty(),
            )
            val first = checkNotNull(state.notice).id
            editor.onAction(ArEditorAction.Confirm)
            editor.onAction(ArEditorAction.NoticeShown(first))
            assertTrue("a second tap starts the time anew", state.notice != null)

            editor.onAction(ArEditorAction.Remove)
            assertNull(state.notice)
        }

    @Test
    fun arPlacement_confirmPlacement_modelPlacedOffline() =
        editorTest {
            place()

            assertEquals(EditorPanel.Idle, state.panel)
            assertEquals(1, placement.state.value.items.size)
            assertEquals(EditorAnnouncement.Placed("Oslo chair"), state.announcement)
        }

    @Test
    fun arPlacement_cancelAPendingModel_pendingModelRemovedByButtonAndBack() =
        editorTest {
            listOf(ArEditorAction.Remove, ArEditorAction.Back).forEach { action ->
                pending()

                editor.onAction(action)

                assertEquals(EditorPanel.Idle, state.panel)
                assertEquals(EditorAnnouncement.Removed("Oslo chair"), state.announcement)
                assertFalse(state.leave)
            }
        }

    @Test
    fun arPlacement_selectAPlacedModel_modelSelectedAndReleased() =
        editorTest {
            place()

            placement.select(itemId = 1)
            assertEquals(EditorPanel.Selected, state.panel)
            assertEquals(EditorAnnouncement.Selected("Oslo chair"), state.announcement)
            editor.onAction(ArEditorAction.Done)
            assertEquals(EditorPanel.Idle, state.panel)
            assertEquals(EditorAnnouncement.SelectionCleared, state.announcement)

            placement.select(itemId = 1)
            editor.onAction(ArEditorAction.Back)
            assertEquals(EditorPanel.Idle, state.panel)
            assertFalse(state.leave)
        }

    @Test
    fun arPlacement_deleteASelectedModel_modelDeletedAtOnce() =
        editorTest {
            place()
            placement.select(itemId = 1)

            editor.onAction(ArEditorAction.Delete)

            assertTrue(
                placement.state.value.items
                    .isEmpty(),
            )
            assertEquals(EditorPanel.Idle, state.panel)
            assertEquals(EditorAnnouncement.Removed("Oslo chair"), state.announcement)
        }

    @Test
    fun arPlacement_leaveTheEditor_exitWithoutPlacedModels() =
        editorTest {
            editor.insert(chair())

            editor.onAction(ArEditorAction.Back)

            assertTrue(state.leave)
            assertFalse(state.discardDialog)
        }

    @Test
    fun arPlacement_leaveTheEditor_changesAreDiscardedOrKept() =
        editorTest {
            place()

            editor.onAction(ArEditorAction.Cancel)
            assertTrue(state.discardDialog)
            assertFalse(state.leave)
            editor.onAction(ArEditorAction.DismissDialog)
            assertFalse(state.discardDialog)

            editor.onAction(ArEditorAction.Back)
            editor.onAction(ArEditorAction.Discard)
            assertTrue(state.leave)
        }

    @Test
    fun arPlacement_editorStateSurvivesInterruptions_pendingModelAfterLimitedTracking() =
        editorTest {
            pending(ReticleState.READY)

            session.emit(SceneSetupState.ReadyForPlacement, ArTracking.INITIALIZING)
            assertNull(state.announcement)
            session.emit(SceneSetupState.ReadyForPlacement)

            assertEquals(EditorPanel.Pending(confirmReady = true), state.panel)
        }

    @Test
    fun arPlacement_editorStateSurvivesInterruptions_sessionFailureClosesTheDialog() =
        editorTest {
            place()
            editor.onAction(ArEditorAction.Cancel)

            session.emit(ArSessionState.Failed(ArSessionError.RUNTIME_FAILED))

            assertFalse(state.discardDialog)
        }

    @Test
    fun arPlacement_editorControlsAreAccessible_reticleIsReadAtMostEveryTwoSeconds() =
        editorTest {
            pending()
            assertEquals(EditorAnnouncement.Pending("Oslo chair"), state.announcement)

            placement.aim(ReticleState.SUITABLE)
            assertEquals(EditorAnnouncement.Pending("Oslo chair"), state.announcement)
            placement.aim(ReticleState.READY)
            assertEquals(EditorAnnouncement.Fits, state.announcement)
            placement.aim(ReticleState.UNSUITABLE)
            advanceTimeBy(1_999)
            assertEquals(EditorAnnouncement.Fits, state.announcement)

            advanceTimeBy(2)
            runCurrent()

            assertEquals(EditorAnnouncement.DoesNotFit(PlacementSurface.FLOOR), state.announcement)
        }

    @Test
    fun onboarding_editorBasicsTipsAreShownOnce_basicsTipsAreCompleted() =
        editorTest {
            (0..2).forEach { step ->
                assertEquals(basics(step), state.tip)
                next()
            }

            assertNull(state.tip)
            assertTrue(basicsDone.isSet())
            editor = editor()
            assertNull(state.tip)
        }

    @Test
    fun onboarding_editorBasicsTipsAreShownOnce_interruptedSetRestarts() =
        editorTest {
            next()
            editor.onAction(ArEditorAction.AddItem)
            assertNull(state.tip)

            editor.onAction(ArEditorAction.CatalogClosed)

            assertEquals(basics(0), state.tip)
            next()
            session.emit(SceneSetupState.ReadyForPlacement, ArTracking.INITIALIZING)
            assertNull(state.tip)
            session.emit(SceneSetupState.ReadyForPlacement)
            assertEquals(basics(0), state.tip)
            assertFalse(basicsDone.isSet())
        }

    @Test
    fun onboarding_modelEditingTipsAreShownOnce_interruptedSetRestartsWithTheSelectedModel() =
        editorTest {
            editor.insert(chair())
            assertNull("no tip while the file is read", state.tip)
            placement.finishLoading()
            assertEquals(editing(0), state.tip)
            next()
            placement.aim(ReticleState.READY)
            assertEquals("the same state of the panel", editing(1), state.tip)

            editor.onAction(ArEditorAction.Confirm)
            assertEquals(basics(0), state.tip)
            placement.select(itemId = 1)

            assertEquals(editing(0), state.tip)
        }

    @Test
    fun onboarding_editorTipsDoNotBlockTheEditor_tipCompletionCannotBeSaved() =
        editorTest {
            pending()
            repeat(3) { next() }
            assertNull(state.tip)

            editor = editor()

            assertEquals(editing(0), state.tip)
            assertFalse(basicsDone.isSet())
        }

    @Test
    fun onboarding_editorTipsDoNotBlockTheEditor_buttonOfThePanelHidesTheTip() =
        editorTest {
            pending()

            editor.onAction(ArEditorAction.Confirm)

            assertNull(state.tip)
            assertTrue(state.notice != null)
        }
}
