package com.roomplannerar.feature.roomscan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.model.RoomModel
import com.roomplannerar.core.ar.scan.FakeRoomScan
import com.roomplannerar.core.ar.scan.LengthUnits
import com.roomplannerar.core.ar.scan.MarkProblem
import com.roomplannerar.core.ar.scan.OpeningProblem
import com.roomplannerar.core.ar.scan.RoomScanFactory
import com.roomplannerar.core.ar.scan.RoomScanState
import com.roomplannerar.core.ar.scan.ScanStep
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.data.connectivity.ConnectionBannerController
import com.roomplannerar.core.data.launch.BusyRegistry
import com.roomplannerar.core.testing.MainDispatcherRule
import com.roomplannerar.feature.roomscan.SampleScans.corners
import com.roomplannerar.feature.roomscan.SampleScans.door
import com.roomplannerar.feature.roomscan.SampleScans.outline
import com.roomplannerar.feature.roomscan.SampleScans.room
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** Robolectric only for the ICU of Android: numbers and characters. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomScanViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val scan = FakeRoomScan().apply { result = room }
    private var openedUnits: LengthUnits? = null
    private val saves = mutableListOf<Pair<String, RoomModel>>()
    private var answer: suspend () -> SaveScanResult = { SaveScanResult.Saved("scan-1") }
    private val busy = BusyRegistry()
    private val banners = mockk<ConnectionBannerController>(relaxed = true)
    private val store = ViewModelStore()
    private val savedState = SavedStateHandle()
    private val model: RoomScanViewModel by lazy { open() }

    private fun open(device: DeviceLengths = SampleScans.metric): RoomScanViewModel {
        val scans =
            RoomScanFactory {
                openedUnits = it
                scan
            }
        val saver =
            ScanSaver { name, model ->
                saves += name to model
                answer()
            }
        val factory =
            viewModelFactory {
                initializer { RoomScanViewModel(scans, saver, { device }, busy, banners, savedState) }
            }
        return ViewModelProvider.create(store, factory)[RoomScanViewModel::class]
    }

    private fun scanning() = model.uiState.value as RoomScanUiState.Scanning

    private fun preview() = model.uiState.value as RoomScanUiState.Preview

    private fun act(vararg actions: RoomScanAction) = actions.forEach(model::onAction)

    private fun test(body: suspend TestScope.() -> Unit) = runTest(main.dispatcher) { body() }

    private fun TestScope.finishScan() {
        model
        scan.emit(outline)
        act(RoomScanAction.Finish)
        advanceTimeBy(RoomScanViewModel.PROCESSING_MILLIS + 1)
    }

    private fun TestScope.saveAs(name: String) {
        act(NameAction.Open, NameAction.Change(name), NameAction.Save)
        runCurrent()
    }

    // Start.

    @Test
    fun roomScan_scanSessionStartStates_cameraIsBusy() =
        test {
            assertEquals(RoomScanUiState.Starting, model.uiState.value)
            scan.emit(RoomScanState.Failed(ArSessionError.CAMERA_UNAVAILABLE))
            assertEquals(RoomScanUiState.StartFailed, model.uiState.value)

            act(RoomScanAction.Retry)

            assertEquals(RoomScanUiState.Starting, model.uiState.value)
        }

    @Test
    fun roomScan_preScanTips_startScanning() =
        test {
            model
            scan.emit(RoomScanState.Tips)
            assertEquals(RoomScanUiState.Tips, model.uiState.value)

            act(RoomScanAction.Start)

            assertEquals(RoomScanState.Scanning(), scanning().scan)
        }

    @Test
    fun roomScan_preScanTips_cancelBeforeScanning() =
        test {
            model
            listOf(RoomScanState.Starting, RoomScanState.Failed(ArSessionError.CAMERA_UNAVAILABLE), RoomScanState.Tips)
                .forEach { scan.emit(it) }
            act(RoomScanAction.Back)

            assertEquals(ScanExit.Discarded, model.exit.value)
            // Before the navigation, otherwise the leaving screen shows an interruption.
            assertTrue(scan.isClosed)
        }

    @Test
    fun roomScan_startANewScan_forcedUpdateAndBannersWaitForTheEnd() {
        model
        assertTrue(busy.isBusy.value)
        verify { banners.setSuppressed(true) }

        store.clear()

        assertFalse(busy.isBusy.value)
        verify { banners.setSuppressed(false) }
        assertTrue(scan.isClosed)
    }

    // Corners and openings.

    @Test
    fun roomScan_guidedCornerCaptureOnAndroid_refusedCornerTellsTheReason() =
        test {
            model
            scan.emit(corners(3))
            val reasons =
                mapOf(
                    MarkProblem.FLOOR_NOT_FOUND to ScanNotice.Kind.FIND_FLOOR,
                    MarkProblem.NOT_ON_FLOOR to ScanNotice.Kind.AIM_AT_FLOOR,
                    // The hint tells it.
                    MarkProblem.TRACKING_LIMITED to null,
                    MarkProblem.TOO_FEW_CORNERS to ScanNotice.Kind.THREE_CORNERS_NEEDED,
                    MarkProblem.WALLS_CROSS to ScanNotice.Kind.WALLS_CROSS_OR_SHORT,
                    MarkProblem.WALL_TOO_SHORT to ScanNotice.Kind.WALLS_CROSS_OR_SHORT,
                    MarkProblem.NOT_ON_WALL to ScanNotice.Kind.NOT_ON_WALL,
                    MarkProblem.OPENING_TOO_SMALL to ScanNotice.Kind.OPENING_TOO_SMALL,
                )
            assertEquals(MarkProblem.entries.toSet(), reasons.keys)
            reasons.forEach { (problem, kind) ->
                scan.markProblem = problem
                act(RoomScanAction.Mark)
                assertEquals(kind, scanning().notice?.kind)
            }
        }

    @Test
    fun roomScan_guidedCornerCaptureOnAndroid_onlyTheShownNoticeGoesAway() =
        test {
            model
            scan.emit(corners(3))
            scan.markProblem = MarkProblem.WALLS_CROSS
            act(RoomScanAction.Mark)
            val first = checkNotNull(scanning().notice)
            act(RoomScanAction.Mark, RoomScanAction.NoticeShown(first))
            val second = checkNotNull(scanning().notice)
            assertEquals(first.kind, second.kind)

            act(RoomScanAction.NoticeShown(second))
            assertNull(scanning().notice)

            // The next good corner takes the reason away at once.
            act(RoomScanAction.Mark)
            scan.markProblem = null
            act(RoomScanAction.Mark)
            assertNull(scanning().notice)
        }

    @Test
    fun roomScan_openingsInGuidedCapture_undoTellsAboutRemovedOpenings() =
        test {
            model
            scan.emit(outline)
            act(RoomScanAction.Undo)
            assertNull(scanning().notice)

            scan.removedOpenings = 1
            act(RoomScanAction.Undo)

            assertEquals(ScanNotice.Kind.OPENINGS_REMOVED, scanning().notice?.kind)
        }

    @Test
    fun roomScan_wallHeightInGuidedCapture_typedHeightGoesToTheScanInMeters() =
        test {
            model
            scan.emit(outline)
            assertEquals(LengthUnits.METRIC, openedUnits)
            assertEquals("2.50", scanning().height.main)

            act(RoomScanAction.ChangeHeight(scanning().height.withMain("2,7")))
            assertEquals(2.7, scan.wallHeightMeters!!, 0.0)
            // The text stays as it was typed.
            assertEquals("2,7", scanning().height.main)

            act(RoomScanAction.ChangeHeight(scanning().height.withMain("")))
            assertNull(scan.wallHeightMeters)
        }

    @Test
    fun roomScan_wallHeightInGuidedCapture_imperialRegion() =
        test {
            val model = open(SampleScans.imperial)
            assertEquals(LengthUnits.IMPERIAL, openedUnits)
            scan.emit(outline)
            val height = (model.uiState.value as RoomScanUiState.Scanning).height

            model.onAction(RoomScanAction.ChangeHeight(height.withMain("8").withInches("0")))

            assertEquals(2.4384, scan.wallHeightMeters!!, 1e-9)
        }

    @Test
    fun roomScan_openingsInGuidedCapture_openingSavedFromTheSheet() =
        test {
            model
            scan.emit(outline.copy(openings = emptyList()))
            act(OpeningAction.Add)
            assertTrue(scanning().isChoosingOpening)
            act(OpeningAction.Choose(OpeningType.DOOR))
            assertFalse(scanning().isChoosingOpening)
            assertEquals(ScanStep.MarkingOpening(OpeningType.DOOR), scanning().scan.step)

            scan.emit(outline.copy(step = ScanStep.EditingOpening(door, isNew = true), openings = emptyList()))
            val sheet = checkNotNull(scanning().opening)
            assertEquals(listOf("0.90", "2.10", null), listOf(sheet.width.main, sheet.height.main, sheet.sill?.main))

            scan.openingProblem = OpeningProblem.DOES_NOT_FIT_WALL
            act(OpeningAction.Change(sheet.copy(width = sheet.width.withMain("9"))), OpeningAction.Save)
            assertEquals(OpeningProblem.DOES_NOT_FIT_WALL, scanning().opening?.problem)
            assertEquals("9", scanning().opening?.width?.main)

            scan.openingProblem = null
            act(OpeningAction.Change(checkNotNull(scanning().opening).copy(width = sheet.width.withMain("0.8"))))
            assertNull(scanning().opening?.problem)
            act(OpeningAction.Save)
            assertEquals(door.copy(widthMeters = 0.8), scan.savedOpening)
            assertNull(scanning().opening)
        }

    @Test
    fun roomScan_openingsInGuidedCapture_openingDeleted() =
        test {
            model
            scan.emit(outline)
            act(OpeningAction.Edit(door.id))
            assertFalse(checkNotNull(scanning().opening).isNew)

            act(OpeningAction.Delete)

            assertTrue(scanning().scan.openings.isEmpty())
            assertEquals(ScanStep.Outline, scanning().scan.step)
        }

    // Exit and interruption.

    @Test
    fun roomScan_cancelScanning_androidExitWithCornersConfirmed() =
        test {
            model
            scan.emit(corners(1))
            act(RoomScanAction.Back)
            assertTrue(scanning().isDiscardAsked)
            assertNull(model.exit.value)

            act(RoomScanAction.Discard)

            assertEquals(ScanExit.Discarded, model.exit.value)
            assertTrue(saves.isEmpty())
        }

    @Test
    fun roomScan_cancelScanning_androidExitDeclined() =
        test {
            model
            scan.emit(corners(3))
            act(RoomScanAction.Back, RoomScanAction.Back)

            assertEquals(SampleScans.scanning(corners(3)), scanning())
            assertNull(model.exit.value)
        }

    @Test
    fun roomScan_cancelScanning_androidExitWithoutCorners() =
        test {
            model
            scan.emit(corners(0))
            act(RoomScanAction.Back)

            assertEquals(ScanExit.Discarded, model.exit.value)
        }

    @Test
    fun roomScan_cancelScanning_backCancelsOnlyTheOpening() =
        test {
            model
            scan.emit(outline)
            act(OpeningAction.Add, RoomScanAction.Back)
            assertFalse(scanning().isChoosingOpening)

            act(OpeningAction.Add, OpeningAction.Choose(OpeningType.WINDOW), RoomScanAction.Back)
            assertEquals(ScanStep.Outline, scanning().scan.step)
            act(OpeningAction.Edit(door.id), RoomScanAction.Back)
            assertEquals(ScanStep.Outline, scanning().scan.step)

            assertFalse(scanning().isDiscardAsked)
            assertNull(model.exit.value)
        }

    @Test
    fun roomScan_scanInterruption_appSentToBackground() =
        test {
            model
            scan.emit(corners(3))
            act(RoomScanAction.Back)

            scan.emit(RoomScanState.Interrupted)
            assertEquals(RoomScanUiState.Interrupted, model.uiState.value)

            act(RoomScanAction.Restart)
            // The dialog is gone with the corners.
            assertEquals(SampleScans.scanning(RoomScanState.Scanning()), scanning())
        }

    @Test
    fun roomScan_scanInterruption_closeLeavesAtOnce() =
        test {
            model
            scan.emit(RoomScanState.Interrupted)

            act(RoomScanAction.Back)

            assertEquals(ScanExit.Discarded, model.exit.value)
        }

    // Result.

    @Test
    fun roomScan_scanResultPreview_processingIsShownBeforeThePreview() =
        test {
            model
            scan.emit(outline)
            act(RoomScanAction.Finish)
            assertEquals(RoomScanUiState.Processing, model.uiState.value)
            act(RoomScanAction.Back)
            assertNull(model.exit.value)

            advanceTimeBy(RoomScanViewModel.PROCESSING_MILLIS + 1)

            assertEquals(RoomScanUiState.Preview(room), model.uiState.value)
        }

    @Test
    fun roomScan_scanResultPreview_closeAfterProcessingError() =
        test {
            scan.result = null
            finishScan()
            assertEquals(RoomScanUiState.ProcessingFailed, model.uiState.value)

            act(RoomScanAction.Back)

            assertEquals(ScanExit.Discarded, model.exit.value)
        }

    @Test
    fun roomScan_scanResultPreview_closePreview() =
        test {
            finishScan()
            act(RoomScanAction.Back)
            assertEquals(RoomScanUiState.Preview(room, isDiscardAsked = true), preview())
            act(RoomScanAction.Back)
            assertEquals(RoomScanUiState.Preview(room), preview())

            act(RoomScanAction.Back, RoomScanAction.Discard)

            assertEquals(ScanExit.Discarded, model.exit.value)
            assertTrue(saves.isEmpty())
        }

    @Test
    fun roomScan_restartScan_restartFromPreview() =
        test {
            finishScan()
            act(RoomScanAction.Restart)

            assertEquals(SampleScans.scanning(RoomScanState.Scanning()), scanning())
            assertNull(model.exit.value)
        }

    @Test
    fun roomScan_restartScan_restartAfterProcessingError() =
        test {
            scan.result = null
            finishScan()
            act(RoomScanAction.Restart)

            assertEquals(SampleScans.scanning(RoomScanState.Scanning()), scanning())
        }

    // Name and saving.

    @Test
    fun roomScan_scanName_validName() =
        test {
            finishScan()
            saveAs("  Kitchen  ")

            assertEquals(listOf("Kitchen" to room), saves)
            assertEquals(ScanExit.Saved("scan-1"), model.exit.value)
            assertTrue(scan.isClosed)
        }

    @Test
    fun roomScan_scanName_nameTooShort() =
        test {
            finishScan()
            act(NameAction.Open)
            listOf("ab", "     ", " ab ", "").forEach { name ->
                act(NameAction.Change(name), NameAction.Save)
                assertEquals(Naming(name, error = NameError.WRONG_LENGTH), preview().naming)
            }
            assertTrue(saves.isEmpty())

            act(NameAction.Change("abc"))
            assertNull(preview().naming?.error)
        }

    @Test
    fun roomScan_scanName_pastedTextTooLong() =
        test {
            finishScan()
            act(NameAction.Open, NameAction.Change("x".repeat(40)))

            assertEquals("x".repeat(30), preview().naming?.name)
        }

    @Test
    fun roomScan_scanName_cancelNaming() =
        test {
            finishScan()
            act(NameAction.Open, NameAction.Change("Kitchen"), RoomScanAction.Back)
            assertEquals(RoomScanUiState.Preview(room), preview())

            act(NameAction.Open)
            assertEquals(Naming(), preview().naming)
        }

    @Test
    fun roomScan_saveScanOnDevice_doubleTapOnSave() =
        test {
            val result = CompletableDeferred<SaveScanResult>()
            answer = { result.await() }
            finishScan()
            saveAs("Kitchen")
            act(NameAction.Save, NameAction.Change("Bedroom"), RoomScanAction.Back)
            runCurrent()
            assertEquals(Naming("Kitchen", isSaving = true), preview().naming)

            result.complete(SaveScanResult.Saved("scan-2"))
            runCurrent()

            assertEquals(1, saves.size)
            assertEquals(ScanExit.Saved("scan-2"), model.exit.value)
        }

    @Test
    fun roomScan_saveScanOnDevice_notEnoughStorage() =
        test {
            answer = { SaveScanResult.NotEnoughStorage }
            finishScan()
            saveAs("Kitchen")
            val failed = Naming("Kitchen", error = NameError.NOT_ENOUGH_STORAGE)
            assertEquals(RoomScanUiState.Preview(room, naming = failed), preview())

            answer = { SaveScanResult.Saved("scan-3") }
            act(NameAction.Save)
            runCurrent()

            assertEquals(ScanExit.Saved("scan-3"), model.exit.value)
        }

    @Test
    fun roomScan_saveScanOnDevice_writeError() =
        test {
            finishScan()
            listOf<suspend () -> SaveScanResult>({ SaveScanResult.Failed }, { throw IOException() }).forEach {
                answer = it
                act(RoomScanAction.Back.takeIf { preview().naming != null } ?: NameAction.Open)
                saveAs("Kitchen")
                assertEquals(Naming("Kitchen", error = NameError.SAVE_FAILED), preview().naming)
            }
            assertNull(model.exit.value)
        }

    @Test
    fun roomScan_unsavedResultAcrossBackgrounding_appSentToBackgroundInPreviewOrNaming() =
        test {
            finishScan()
            act(NameAction.Open, NameAction.Change("Kitchen"))
            val before = preview()

            // What a new activity gets: the same ViewModel with the same state.
            assertEquals(before, open().uiState.value)
            assertEquals(room, before.model)
            assertEquals("Kitchen", before.naming?.name)
        }

    @Test
    fun roomScan_unsavedResultAcrossBackgrounding_processKilledBeforeSave() =
        test {
            finishScan()
            assertFalse(model.isRestored)
            store.clear()

            val restored = open()

            assertTrue(restored.isRestored)
            assertEquals(ScanExit.Discarded, restored.exit.value)
            assertTrue(saves.isEmpty())
        }
}
