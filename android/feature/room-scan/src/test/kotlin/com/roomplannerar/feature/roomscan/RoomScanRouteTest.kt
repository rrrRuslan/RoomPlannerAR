package com.roomplannerar.feature.roomscan

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import com.roomplannerar.core.ar.scan.FakeRoomScan
import com.roomplannerar.core.ar.scan.RoomScanFactory
import com.roomplannerar.core.ar.scan.RoomScanState
import com.roomplannerar.core.data.launch.BusyRegistry
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomScanRouteTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val scan = FakeRoomScan().apply { result = SampleScans.room }
    private val exits = mutableListOf<String>()
    private lateinit var model: RoomScanViewModel
    private lateinit var view: View

    private fun show(savedState: SavedStateHandle = SavedStateHandle()) {
        model =
            RoomScanViewModel(
                scans = RoomScanFactory { scan },
                saver = { name, _ -> SaveScanResult.Saved("id of $name") },
                lengthsReader = { SampleScans.metric },
                busyRegistry = BusyRegistry(),
                banners = mockk(relaxed = true),
                savedState = savedState,
            )
        compose.mainClock.autoAdvance = false // the spinner never stops
        compose.setContent {
            view = LocalView.current
            RoomPlannerTheme { RoomScanRoute({ exits += "exit" }, { exits += it }, viewModel = model) }
        }
        settle()
    }

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)
        compose.waitForIdle()
    }

    private fun emit(state: RoomScanState) {
        compose.runOnUiThread { scan.emit(state) }
        settle()
    }

    private fun act(vararg actions: RoomScanAction) {
        compose.runOnUiThread { actions.forEach(model::onAction) }
        settle()
    }

    private fun toPreview() {
        emit(SampleScans.outline)
        act(RoomScanAction.Finish)
        compose.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.idleMainLooper(
                SETTLE_MILLIS,
                TimeUnit.MILLISECONDS,
            )
            model.uiState.value is RoomScanUiState.Preview
        }
        settle()
    }

    @Test
    fun roomScan_preScanTips_cancelBeforeScanning() {
        show()
        emit(RoomScanState.Tips)

        compose.onNodeWithText("Cancel").performClick()
        settle()

        assertEquals(listOf("exit"), exits)
    }

    @Test
    fun roomScan_saveScanOnDevice_scanSaved() {
        show()
        toPreview()

        act(NameAction.Open, NameAction.Change("Kitchen"), NameAction.Save)

        assertEquals(listOf("id of Kitchen"), exits)
    }

    @Test
    fun roomScan_startANewScan_screenStaysOnWhileScanning() {
        show()
        assertTrue(view.keepScreenOn)
        emit(SampleScans.corners(2))
        assertTrue(view.keepScreenOn)

        toPreview()

        assertFalse(view.keepScreenOn)
    }

    @Test
    fun roomScan_unsavedResultAcrossBackgrounding_processKilledBeforeSave() {
        show(SavedStateHandle(mapOf("opened" to true)))

        compose.onNodeWithText("Starting").assertDoesNotExist()
        assertEquals(listOf("exit"), exits)
    }

    private companion object {
        const val SETTLE_MILLIS = 1_000L
    }
}
