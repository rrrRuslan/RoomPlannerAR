package com.roomplannerar.ar_bridge

import android.Manifest
import android.app.Activity
import android.os.Looper
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.roomplannerar.core.ar.session.ArSessionModel
import io.flutter.plugin.common.MethodChannel
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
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
    @Test
    fun permissions_cameraAccessLostWhileTheArScreenIsOpen_viewRunsTheSession() {
        val activity = Robolectric.buildActivity(LikeFlutterActivity::class.java).setup().get()
        shadowOf(activity.application).denyPermissions(Manifest.permission.CAMERA)
        val sent = mutableListOf<Map<String, Any>>()
        val handler = ArSessionHandler(::ArSessionModel, CoroutineScope(Dispatchers.Unconfined), sent::add)
        val factory = ArViewFactory(handler) { activity }
        val view = factory.create(activity, 0, null)
        activity.setContentView(view.view, ViewGroup.LayoutParams(300, 600))

        handler.handle("openSession", mockk<MethodChannel.Result>(relaxed = true))
        shadowOf(Looper.getMainLooper()).idle()

        val expected = listOf(mapOf("session" to "starting"), mapOf("session" to "failed", "error" to PERMISSION))
        assertEquals(expected, sent)
        view.dispose()
        shadowOf(Looper.getMainLooper()).idle()
    }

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
