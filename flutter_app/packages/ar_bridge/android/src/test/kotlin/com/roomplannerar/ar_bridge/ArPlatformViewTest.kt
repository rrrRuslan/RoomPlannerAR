package com.roomplannerar.ar_bridge

import android.Manifest
import android.app.Activity
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.roomplannerar.core.ar.scan.FakeRoomScan
import com.roomplannerar.core.ar.scan.LengthUnits
import com.roomplannerar.core.ar.scan.RoomScan
import com.roomplannerar.core.ar.scan.RoomScanModel
import com.roomplannerar.core.ar.scan.RoomScanState
import com.roomplannerar.core.ar.scan.ScanPhone
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.session.ArSessionModel
import io.flutter.plugin.common.MethodChannel
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Compose inside a plain activity, like `FlutterActivity`; stops before the camera, which needs a phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArPlatformViewTest {
    private val activity = Robolectric.buildActivity(LikeFlutterActivity::class.java).setup().get()
    private val sent = mutableListOf<Map<String, Any>>()
    private val sessions = ArSessionHandler(::ArSessionModel, CoroutineScope(Dispatchers.Unconfined), sent::add)
    private val scans = mutableListOf<RoomScan>(RoomScanModel(LengthUnits.METRIC), FakeRoomScan())
    private val scanHandler = RoomScanHandler({ scans.removeAt(0) }, CoroutineScope(Dispatchers.Unconfined))
    private val platformView = ArViewFactory(sessions, scanHandler) { activity }.create(activity, 0, null)
    private val view = checkNotNull(platformView.view)

    /** One test: Compose keeps the main looper of the first one in a static. */
    @Test
    fun permissions_cameraAccessLostWhileTheArScreenIsOpen_viewRunsTheSessionAndTheScan() {
        shadowOf(activity.application).denyPermissions(Manifest.permission.CAMERA)
        activity.setContentView(view, ViewGroup.LayoutParams(300, 600))

        sessions.handle("openSession", mockk<MethodChannel.Result>(relaxed = true))
        idle()
        val expected = listOf(mapOf("session" to "starting"), mapOf("session" to "failed", "error" to PERMISSION))
        assertEquals(expected, sent)
        sessions.close()

        val denied = scans.first()
        scanCall("openScan")
        assertEquals(RoomScanState.Failed(ArSessionError.CAMERA_PERMISSION_DENIED), denied.state.value)
        scanCall("closeScan")
        assertFalse(view.keepsScreenOn())

        // The view has the scan until its result, and again after Restart: then it keeps the screen on.
        val fake = scans.first() as FakeRoomScan
        scanCall("openScan")
        assertTrue(view.keepsScreenOn())
        fake.emit(result())
        idle()
        assertFalse(view.keepsScreenOn())
        scanCall("openScan", mapOf("withTips" to false))
        assertTrue(view.keepsScreenOn())

        platformView.dispose()
        idle()
    }

    private fun scanCall(
        method: String,
        arguments: Any? = null,
    ) {
        scanHandler.handle(method, arguments, mockk(relaxed = true))
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun result(): RoomScanState {
        val phone = ScanPhone().start().closeRoom()
        phone.scan.finish()
        return phone.scan.state.value
    }

    private fun View.keepsScreenOn(): Boolean =
        keepScreenOn || (this is ViewGroup && (0 until childCount).any { getChildAt(it).keepsScreenOn() })

    class LikeFlutterActivity :
        Activity(),
        LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)

        override fun onResume() {
            super.onResume()
            lifecycle.currentState = Lifecycle.State.RESUMED
        }
    }

    private companion object {
        const val PERMISSION = "cameraPermissionDenied"
    }
}
