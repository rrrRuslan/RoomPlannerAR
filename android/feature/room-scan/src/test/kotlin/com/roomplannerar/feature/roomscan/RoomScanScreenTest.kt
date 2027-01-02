package com.roomplannerar.feature.roomscan

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.scan.CornerReticle
import com.roomplannerar.core.ar.scan.HeightProblem
import com.roomplannerar.core.ar.scan.OpeningProblem
import com.roomplannerar.core.ar.scan.ScanHint
import com.roomplannerar.core.ar.scan.ScanStep
import com.roomplannerar.core.ar.scan.WallHeight
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import com.roomplannerar.feature.roomscan.SampleScans.corners
import com.roomplannerar.feature.roomscan.SampleScans.imperial
import com.roomplannerar.feature.roomscan.SampleScans.metric
import com.roomplannerar.feature.roomscan.SampleScans.outline
import com.roomplannerar.feature.roomscan.SampleScans.room
import com.roomplannerar.feature.roomscan.SampleScans.scanning
import com.roomplannerar.feature.roomscan.SampleScans.sheet
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What each state looks like and which action each control gives. The camera is a grey background. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class RoomScanScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val actions = mutableListOf<RoomScanAction>()
    private var state by mutableStateOf<RoomScanUiState>(RoomScanUiState.Starting)

    private fun show(
        first: RoomScanUiState,
        device: DeviceLengths = metric,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        state = first
        // The spinners and the cursors never stop.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RoomPlannerTheme(darkTheme = dark) {
                RoomScanScreen(state, LengthFormat(compose.activity, device), { actions += it }) {
                    Box(Modifier.fillMaxSize().background(Color.Gray))
                }
            }
        }
        settle()
    }

    private fun settle(millis: Long = 1_000) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(millis)
        compose.waitForIdle()
    }

    /** The whole screen: dialogs and sheets have windows of their own. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun snapshot(
        name: String,
        options: RoborazziOptions = RoborazziOptions(),
    ) = captureScreenRoboImage("src/test/snapshots/$name.png", roborazziOptions = options)

    /**
     * For a snapshot right after a tap on a button only: one pixel may differ. The screen capture on macOS leaves a
     * single fully transparent pixel in the middle of that button, and Linux (CI) paints it.
     */
    private val oneTransparentPixel =
        RoborazziOptions(
            compareOptions = RoborazziOptions.CompareOptions(resultValidator = { it.pixelDifferences <= 1 }),
        )

    private fun text(value: String) = compose.onNodeWithText(value)

    private fun button(label: String) = compose.onNodeWithContentDescription(label)

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasContentDescription(label))

    private fun press(value: String) {
        text(value).performClick()
        settle()
    }

    // Start.

    @Test
    fun roomScan_scanSessionStartStates_starting() {
        show(RoomScanUiState.Starting)

        text("Starting").assertIsDisplayed()
        press("Cancel")

        assertEquals(listOf<RoomScanAction>(RoomScanAction.Back), actions)
        snapshot("starting")
    }

    @Test
    fun roomScan_scanSessionStartStates_cameraIsBusy() {
        show(RoomScanUiState.StartFailed)

        text("Could not start scanning").assertIsFocused()
        press("Retry")
        press("Close")

        assertEquals(listOf(RoomScanAction.Retry, RoomScanAction.Back), actions)
        snapshot("start_failed")
    }

    @Test
    fun roomScan_preScanTips_startScanning() {
        show(RoomScanUiState.Tips)

        text("Walk to each corner of the room.").assertIsDisplayed()
        press("Cancel")
        press("Start")

        assertEquals(listOf(RoomScanAction.Back, RoomScanAction.Start), actions)
        snapshot("tips")
    }

    @Test
    fun roomScan_preScanTips_largeFont() {
        show(RoomScanUiState.Tips, dark = true, fontScale = 2f)

        text("Start").assertIsDisplayed()
        text("Cancel").assertIsDisplayed()
        snapshot("tips_large_font_dark")
    }

    // Corners.

    @Test
    fun roomScan_guidedCornerCaptureOnAndroid_floorNotDetected() {
        show(scanning(corners(0, CornerReticle.NO_FLOOR)))

        text("Move your phone slowly over the floor").assertIsDisplayed()
        text("Undo").assertDoesNotExist()
        text("Finish").assertDoesNotExist()
        // It looks inactive, but a tap has to tell why.
        button("Mark corner").assertIsNotEnabled().performClick()

        assertEquals(listOf<RoomScanAction>(RoomScanAction.Mark), actions)
        snapshot("corners_no_floor", oneTransparentPixel)
    }

    @Test
    fun roomScan_guidedCornerCaptureOnAndroid_undoLastCorner() {
        show(scanning(corners(3)))

        text("Aim at a corner on the floor, then tap +").assertIsDisplayed()
        button("Undo last corner").performClick()
        button("Mark corner").assertIsEnabled().performClick()

        assertEquals(listOf(RoomScanAction.Undo, RoomScanAction.Mark), actions)
        snapshot("corners", oneTransparentPixel)
    }

    @Test
    fun roomScan_guidedCornerCaptureOnAndroid_closingTheOutline() {
        show(scanning(corners(4, CornerReticle.CLOSES_OUTLINE)), dark = true)

        text("Tap to close the room").assertIsDisplayed()
        // Said instead of the visible text.
        button("Ready to close the room").assertExists()
        button("Close room").assertIsEnabled()
        snapshot("corners_closing_dark")
    }

    @Test
    fun roomScan_guidedCornerCaptureOnAndroid_refusedCornerShowsTheReasonForFourSeconds() {
        val notice = ScanNotice(ScanNotice.Kind.WALLS_CROSS_OR_SHORT)
        show(scanning(corners(3)).copy(notice = notice))

        text("Walls can't cross or be too short").assertIsDisplayed()
        snapshot("corners_refused")
        assertEquals(emptyList<RoomScanAction>(), actions)
        settle(3_100)

        assertEquals(listOf<RoomScanAction>(RoomScanAction.NoticeShown(notice)), actions)
    }

    @Test
    fun roomScan_guidedCornerCaptureOnAndroid_screenReaderHearsTheCorners() {
        show(scanning(corners(0, CornerReticle.NO_FLOOR)))

        state = scanning(corners(0))
        settle()
        button("Floor found").assertExists()

        state = scanning(corners(1))
        settle()
        button("Corner 1 marked").assertExists()

        state = scanning(corners(2))
        settle()
        button("Corner 2 marked. Wall length 4.20 m").assertExists()
    }

    @Test
    fun roomScan_guidedCornerCaptureOnAndroid_largeFont() {
        show(scanning(corners(3)), fontScale = 2f)

        button("Mark corner").assertIsDisplayed()
        button("Undo last corner").assertIsDisplayed()
        snapshot("corners_large_font")
    }

    // Hints.

    @Test
    fun roomScan_scanningGuidanceHints_lowLight() {
        show(scanning(corners(2).copy(hint = ScanHint.LOW_LIGHT)))

        text("Turn on the lights").assertIsDisplayed()
        text("Aim at a corner on the floor, then tap +").assertDoesNotExist()
        snapshot("hint_low_light")
    }

    @Test
    fun roomScan_scanningGuidanceHints_conditionResolved() {
        val hints =
            mapOf(
                ScanHint.FAST_MOTION to "Slow down",
                ScanHint.FEW_DETAILS to "Point the camera at a surface with more detail",
                ScanHint.TOO_CLOSE to "Move farther away",
                ScanHint.MOVE_SLOWLY to "Move your phone slowly",
            )
        show(scanning(corners(2)))

        hints.forEach { (hint, message) ->
            state = scanning(corners(2).copy(hint = hint))
            settle()
            text(message).assertIsDisplayed()

            state = scanning(corners(2))
            settle()
            text(message).assertDoesNotExist()
            button("Undo last corner").assertExists()
        }
    }

    // The closed outline.

    @Test
    fun roomScan_wallHeightInGuidedCapture_defaultHeightAccepted() {
        show(scanning(outline))

        field("Wall height, meters").assertTextContains("2.50")
        text("Door · 0.90 × 2.10 m").assertIsDisplayed()
        press("Finish")
        button("Undo last corner").performClick()

        assertEquals(listOf(RoomScanAction.Finish, RoomScanAction.Undo), actions)
        snapshot("outline")
    }

    @Test
    fun roomScan_wallHeightInGuidedCapture_typing() {
        show(scanning(outline))

        field("Wall height, meters").performTextReplacement("2,7x5")

        val height = LengthInput(metric.units, "2,75")
        assertEquals(listOf<RoomScanAction>(RoomScanAction.ChangeHeight(height)), actions)
    }

    @Test
    fun roomScan_wallHeightInGuidedCapture_metricHeightBoundaries() {
        show(scanning(outline.copy(wallHeight = WallHeight(1.49, HeightProblem.OUT_OF_RANGE))))

        text("Enter a height from 1.50 to 6.00 m").assertIsDisplayed()
        text("Finish").assertIsNotEnabled()
        snapshot("outline_wrong_height")
    }

    @Test
    fun roomScan_wallHeightInGuidedCapture_imperialHeightBoundaries() {
        val scan = outline.copy(wallHeight = WallHeight(1.2446, HeightProblem.OUT_OF_RANGE))
        show(scanning(scan, imperial), imperial, dark = true)

        field("Wall height, feet").assertTextContains("4")
        field("Wall height, inches").assertTextContains("1")
        text("Door · 2 ft 11 in × 6 ft 11 in").assertIsDisplayed()
        text("Enter a height from 4 ft 11 in to 19 ft 8 in").assertIsDisplayed()
        snapshot("outline_imperial_dark")
    }

    @Test
    fun roomScan_wallHeightInGuidedCapture_heightLowerThanAnOpening() {
        show(scanning(outline.copy(wallHeight = WallHeight(2.0, HeightProblem.LOWER_THAN_OPENING))))

        text("The walls must be at least as high as the openings").assertIsDisplayed()
        text("Finish").assertIsNotEnabled()
    }

    @Test
    fun roomScan_wallHeightInGuidedCapture_largeFont() {
        show(scanning(outline, imperial), imperial, fontScale = 2f)

        text("Finish").assertIsDisplayed()
        snapshot("outline_large_font")
    }

    // Openings.

    @Test
    fun roomScan_openingsInGuidedCapture_chooseTheType() {
        show(scanning(outline))
        press("Add opening")
        state = scanning(outline).copy(isChoosingOpening = true)
        settle()
        // The sheet slides in only after its window has been laid out.
        settle()
        snapshot("opening_types")
        press("Window")

        assertEquals(listOf(OpeningAction.Add, OpeningAction.Choose(OpeningType.WINDOW)), actions)
    }

    @Test
    fun roomScan_openingsInGuidedCapture_twoCornersOfADoor() {
        show(scanning(outline.copy(step = ScanStep.MarkingOpening(OpeningType.DOOR, isOnWall = true))))

        text("Aim at one corner of the door, then tap +").assertIsDisplayed()
        text("Undo").assertDoesNotExist()
        text("Finish").assertDoesNotExist()
        snapshot("opening_marking")

        state = scanning(outline.copy(step = ScanStep.MarkingOpening(OpeningType.DOOR, isFirstCornerMarked = true)))
        settle()
        text("Aim at the opposite corner, then tap +").assertIsDisplayed()
        button("Mark corner").assertIsNotEnabled()
        button("Undo last corner").performClick()
        button("Cancel opening").performClick()

        assertEquals(listOf(RoomScanAction.Undo, RoomScanAction.Back), actions)
    }

    @Test
    fun roomScan_openingsInGuidedCapture_sheetWithTheSizes() {
        show(sheet())

        field("Width, meters").assertTextContains("1.20").performTextReplacement("1.3")
        press("Save")
        press("Delete")

        val changed = requireNotNull(sheet().opening).copy(width = LengthInput(metric.units, "1.3"))
        assertEquals(listOf(OpeningAction.Change(changed), OpeningAction.Save, OpeningAction.Delete), actions)
        snapshot("opening_sheet")
    }

    @Test
    fun roomScan_openingsInGuidedCapture_overlappingOpenings() {
        show(sheet(imperial, OpeningProblem.OVERLAPS), imperial, dark = true)

        text("Openings can't overlap").assertIsDisplayed()
        snapshot("opening_sheet_error_dark")
    }

    // Exit and interruption.

    @Test
    fun roomScan_cancelScanning_androidExitWithCornersAsks() {
        show(scanning(corners(2)).copy(isDiscardAsked = true))

        text("The corners you marked will be lost.").assertIsDisplayed()
        press("Keep scanning")
        press("Discard")

        assertEquals(listOf(RoomScanAction.Back, RoomScanAction.Discard), actions)
        snapshot("discard_corners")
    }

    @Test
    fun roomScan_cancelScanning_closeAndSystemBackAreTheSame() {
        show(scanning(corners(2)))

        button("Cancel scan").performClick()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        assertEquals(listOf<RoomScanAction>(RoomScanAction.Back, RoomScanAction.Back), actions)
    }

    @Test
    fun roomScan_scanInterruption_restartOrClose() {
        show(RoomScanUiState.Interrupted)

        text("Scan interrupted").assertIsFocused()
        press("Restart")
        press("Close")

        assertEquals(listOf(RoomScanAction.Restart, RoomScanAction.Back), actions)
        snapshot("interrupted")
    }

    // Result.

    @Test
    fun roomScan_scanResultPreview_processing() {
        show(RoomScanUiState.Processing)

        text("Processing scan").assertIsDisplayed()
        snapshot("processing")
    }

    @Test
    fun roomScan_scanResultPreview_processingFails() {
        show(RoomScanUiState.ProcessingFailed)

        text("Could not process the scan").assertIsFocused()
        press("Restart")
        press("Close")

        assertEquals(listOf(RoomScanAction.Restart, RoomScanAction.Back), actions)
        snapshot("processing_failed")
    }

    @Test
    fun roomScan_scanResultPreview_previewShown() {
        show(RoomScanUiState.Preview(room))

        button("Room plan, 6 walls, 1 door, 1 window").assertIsDisplayed()
        text("Wall height: 2.50 m").assertIsDisplayed()
        press("Restart")
        press("Done")
        button("Close").performClick()

        assertEquals(listOf(RoomScanAction.Restart, NameAction.Open, RoomScanAction.Back), actions)
        snapshot("preview", oneTransparentPixel)
    }

    @Test
    fun roomScan_scanResultPreview_imperialAndDark() {
        show(RoomScanUiState.Preview(room), imperial, dark = true)

        text("Wall height: 8 ft 2 in").assertIsDisplayed()
        snapshot("preview_imperial_dark")
    }

    @Test
    fun roomScan_scanResultPreview_largeFont() {
        show(RoomScanUiState.Preview(room), fontScale = 2f)

        text("Done").assertIsDisplayed()
        text("Restart").assertIsDisplayed()
        snapshot("preview_large_font")
    }

    @Test
    fun roomScan_scanResultPreview_closePreviewAsks() {
        show(RoomScanUiState.Preview(room, isDiscardAsked = true), dark = true)

        text("This scan will be lost.").assertIsDisplayed()
        press("Cancel")
        press("Discard")

        assertEquals(listOf(RoomScanAction.Back, RoomScanAction.Discard), actions)
        snapshot("discard_result_dark")
    }

    // Name.

    @Test
    fun roomScan_scanName_emptyFieldHasTheFocus() {
        show(RoomScanUiState.Preview(room, naming = Naming()))

        field("Name of scan").assertIsFocused().performTextInput("Kitchen")
        settle()
        press("Save")

        assertEquals(listOf(NameAction.Change("Kitchen"), NameAction.Save), actions)
    }

    @Test
    fun roomScan_scanName_nameDialog() {
        show(RoomScanUiState.Preview(room, naming = Naming("Kitchen")))

        snapshot("name")
        button("Clear name").performClick()
        press("Cancel")

        assertEquals(listOf(NameAction.Change(""), RoomScanAction.Back), actions)
    }

    @Test
    fun roomScan_scanName_nameTooShort() {
        show(RoomScanUiState.Preview(room, naming = Naming("ab", error = NameError.WRONG_LENGTH)), dark = true)

        text("The field must contain from 3 to 30 characters").assertIsDisplayed()
        field("Name of scan").assertIsFocused()
        snapshot("name_short_dark")
    }

    @Test
    fun roomScan_saveScanOnDevice_saving() {
        show(RoomScanUiState.Preview(room, naming = Naming("Kitchen", isSaving = true)))

        button("Name of scan").assertIsNotEnabled()
        text("Cancel").assertIsNotEnabled()
        button("Saving").assertIsDisplayed()
        snapshot("name_saving")
    }

    @Test
    fun roomScan_saveScanOnDevice_notEnoughStorage() {
        show(RoomScanUiState.Preview(room, naming = Naming("Kitchen", error = NameError.NOT_ENOUGH_STORAGE)))

        text("Not enough storage space. Free up space and try again.").assertIsDisplayed()
        text("Save").assertIsEnabled()
        snapshot("name_no_storage")
    }

    @Test
    fun roomScan_saveScanOnDevice_writeErrorWithALargeFont() {
        val naming = Naming("Kitchen", error = NameError.SAVE_FAILED)
        show(RoomScanUiState.Preview(room, naming = naming), fontScale = 2f)

        text("Could not save the scan. Please try again.").assertExists()
        text("Save").assertIsDisplayed()
        snapshot("name_error_large_font")
    }
}
