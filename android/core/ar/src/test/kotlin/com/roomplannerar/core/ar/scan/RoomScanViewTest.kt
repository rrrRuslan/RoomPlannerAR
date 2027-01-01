package com.roomplannerar.core.ar.scan

import android.Manifest
import android.app.Application
import android.net.ConnectivityManager
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import com.dropbox.differ.ImageComparator
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.setup.CameraPose
import com.roomplannerar.core.ar.setup.Vector3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.sqrt

/** SceneView needs a phone: the tests stop before the camera starts and draw over a grey background. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoomScanViewTest {
    @get:Rule
    val compose = createComposeRule()

    private val labels = ScanLabels({ "%.2f m".format(it) }, TextStyle(Color.Black, 14.sp), Color.White)

    @Test
    fun roomScan_startANewScan_cameraDenied() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).denyPermissions(Manifest.permission.CAMERA)
        val scan = RoomScanModel(LengthUnits.METRIC)

        compose.setContent { RoomScanView(scan, labels) }
        compose.waitForIdle()

        assertEquals(RoomScanState.Failed(ArSessionError.CAMERA_PERMISSION_DENIED), scan.state.value)
    }

    @Test
    fun roomScan_startANewScan_screenStaysOnWhileScanning() {
        var isOpen by mutableStateOf(true)
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            if (isOpen) RoomScanView(FakeRoomScan(), labels)
        }
        compose.runOnIdle { assertTrue(view.keepScreenOn) }

        isOpen = false
        compose.runOnIdle { assertFalse(view.keepScreenOn) }
    }

    @Test
    fun roomScan_guidedCornerCapture_overlayWhileMarkingCorners() {
        val phone = ScanPhone().start().apply { markAll(0.0 to 0.0, 4.0 to 0.0, 4.0 to 3.0) }
        phone.look(2.0, 3.0)

        snapshot("corners", phone)
    }

    @Test
    fun roomScan_guidedCornerCapture_overlayAtTheFirstCorner() {
        val phone = ScanPhone().start().apply { markAll(0.0 to 0.0, 4.0 to 0.0, 4.0 to 3.0, 0.5 to 3.0) }
        phone.look(0.1, 0.1)

        snapshot("closing", phone)
    }

    @Test
    fun roomScan_openingsInGuidedCapture_overlayWhileMarkingAWindow() {
        val phone = ScanPhone().start().closeRoom()
        phone.save(phone.measure(OpeningType.DOOR, 0.5, 1.4, 0.0, 2.0))
        phone.scan.addOpening(OpeningType.WINDOW)
        phone.mark(2.0, 0.0, 0.9)
        phone.look(3.2, 0.0, 2.0)

        snapshot("opening", phone)
    }

    @Test
    fun roomScan_guidedCornerCapture_guidedCaptureOffline() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val network = app.getSystemService(ConnectivityManager::class.java)
        shadowOf(network).clearAllNetworks()
        shadowOf(network).setActiveNetworkInfo(null)
        assertNull(network.activeNetwork)

        val scan = ScanPhone().start().closeRoom().scan
        scan.finish()

        assertTrue(scan.state.value is RoomScanState.Finished)
    }

    /** From behind the user, to see the whole room. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun snapshot(
        name: String,
        phone: ScanPhone,
    ) {
        val forward = Vector3(0.0, -0.8, -1.0).unit()
        val up = Vector3(0.0, 1.0, -0.8).unit()
        val drawing =
            checkNotNull(phone.scan.drawing(ScanLens(CameraPose(Vector3(2.0, 3.0, 6.0), forward, up), 2.2, 1.1)))
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF8A8F98))) {
                ScanOverlay(drawing, labels, Modifier.fillMaxSize())
            }
        }
        compose.onRoot().captureRoboImage(
            "src/test/snapshots/room_scan_overlay_$name.png",
            roborazziOptions =
                RoborazziOptions(
                    compareOptions = RoborazziOptions.CompareOptions(resultValidator = { isNearlySame(name, it) }),
                ),
        )
    }

    /**
     * macOS and Linux (CI) smooth the slanted lines differently, by about 0.001 % of the pixels. The smallest thing that may go missing,
     * a corner, changes 0.052 % of the pixels; what the lines and the labels say is checked by [ScanDrawingTest].
     */
    private fun isNearlySame(
        name: String,
        result: ImageComparator.ComparisonResult,
    ): Boolean {
        val percent = result.pixelDifferences * 100.0 / result.pixelCount
        println("room_scan_overlay_$name: ${result.pixelDifferences} pixels differ, %.4f %%".format(percent))
        return percent <= MAX_DIFFERENCE_PERCENT
    }

    private fun Vector3.unit() = this * (1 / sqrt(dot(this)))

    private companion object {
        const val MAX_DIFFERENCE_PERCENT = 0.01
    }
}
