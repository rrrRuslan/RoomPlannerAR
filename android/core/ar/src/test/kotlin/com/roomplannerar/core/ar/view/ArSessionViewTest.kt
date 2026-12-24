package com.roomplannerar.core.ar.view

import android.Manifest
import android.app.Application
import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.google.ar.core.Pose
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.session.ArSessionModel
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.ar.session.FakeArSession
import com.roomplannerar.core.ar.setup.CameraPose
import com.roomplannerar.core.ar.setup.Vector3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** SceneView needs a phone: these tests stop before the camera starts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArSessionViewTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun permissions_cameraAccessLostWhileTheArScreenIsOpen_cameraDoesNotStart() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).denyPermissions(Manifest.permission.CAMERA)
        val session = ArSessionModel()

        compose.setContent { ArSessionView(session) }
        compose.waitForIdle()
        val denied = ArSessionState.Failed(ArSessionError.CAMERA_PERMISSION_DENIED)
        assertEquals(denied, session.state.value)

        // The retry checks again.
        compose.runOnIdle { session.retry() }
        compose.waitForIdle()
        assertEquals(denied, session.state.value)
    }

    @Test
    fun arSessionSetup_screenStaysOnDuringArDesignSessions_timeoutRestoredAfterExit() {
        var isOpen by mutableStateOf(true)
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            if (isOpen) ArSessionView(FakeArSession())
        }
        compose.runOnIdle { assertTrue(view.keepScreenOn) }

        isOpen = false
        compose.runOnIdle { assertFalse(view.keepScreenOn) }
    }

    @Test
    fun arSessionSetup_startPositionStep_touchesBelongToTheScreen() {
        var clicks = 0
        compose.setContent {
            Box(Modifier.testTag("screen").clickable { clicks++ }) {
                ArSessionView(FakeArSession(), Modifier.fillMaxSize())
            }
        }

        compose.onNodeWithTag("screen").performClick()

        compose.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun arSessionSetup_startPositionStep_poseOfThePhone() {
        assertEquals(
            CameraPose(Vector3(1.0, 1.5, 2.0), Vector3(0.0, 0.0, -1.0), Vector3(0.0, 1.0, 0.0)),
            Pose.makeTranslation(1f, 1.5f, 2f).toCameraPose().rounded(),
        )
    }

    /** Without negative zeros, which are not equal to zeros. */
    private fun CameraPose.rounded() = CameraPose(position.rounded(), forward.rounded(), up.rounded())

    private fun Vector3.rounded() = Vector3(x + 0.0, y + 0.0, z + 0.0)
}
