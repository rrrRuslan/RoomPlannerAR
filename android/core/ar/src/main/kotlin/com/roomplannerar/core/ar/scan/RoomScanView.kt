package com.roomplannerar.core.ar.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.google.ar.core.Config
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.ar.session.ArTracking
import com.roomplannerar.core.ar.session.arTracking
import com.roomplannerar.core.ar.session.toArSessionError
import com.roomplannerar.core.ar.view.cameraConfig
import com.roomplannerar.core.ar.view.isCameraAllowed
import com.roomplannerar.core.ar.view.toCameraPose
import io.github.sceneview.ar.ARSceneView

/**
 * The camera of [scan], from [RoomScanFactory], with the reticle, the corners, the walls and their lengths; black
 * without a camera, also with a fake scan. Everything else on the screen, and every touch, belongs to the caller.
 *
 * Keep it in the composition from the start to [RoomScanState.Finished], also under the error and the interruption: it
 * runs the camera and keeps the screen on.
 */
@Composable
fun RoomScanView(
    scan: RoomScan,
    labels: ScanLabels,
    modifier: Modifier = Modifier,
) {
    // Before the camera: SceneView puts back the flag it finds, so this effect has to be the last to leave.
    val view = LocalView.current
    DisposableEffect(view) {
        val before = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = before }
    }
    Box(modifier.background(Color.Black)) {
        if (scan is RoomScanModel) {
            LaunchedEffect(scan) { scan.session.state.collect(scan::onSession) }
            LifecycleResumeEffect(scan) { onPauseOrDispose { scan.onPaused() } }
            if (isCameraAllowed(scan.session)) Camera(scan, labels)
        }
        // On top of the camera, so that SceneView gets no touches; they go on to the parents.
        Box(Modifier.fillMaxSize().pointerInput(Unit) {})
    }
}

@Composable
private fun Camera(
    model: RoomScanModel,
    labels: ScanLabels,
) {
    var drawing by remember(model) { mutableStateOf<ScanDrawing?>(null) }
    var anchors by remember(model) { mutableStateOf(CornerAnchors()) }
    ARSceneView(
        modifier = Modifier.fillMaxSize(),
        sessionCameraConfig = ::cameraConfig,
        planeFindingMode = Config.PlaneFindingMode.HORIZONTAL,
        depthMode = Config.DepthMode.DISABLED,
        planeDepthOcclusion = false,
        planeRenderer = false,
        onSessionCreated = {
            anchors = CornerAnchors()
            model.onWorldCreated()
        },
        onSessionFailed = { exception ->
            model.session.onFailed(
                exception.toArSessionError(wasRunning = model.session.state.value is ArSessionState.Running),
            )
        },
        onSessionUpdated = { session, frame ->
            val camera = frame.camera
            val tracking = arTracking(camera.trackingState, camera.trackingFailureReason)
            if (tracking == ArTracking.NORMAL) anchors.update(session, model)
            model.onFrame(
                timeMillis = frame.timestamp / NANOS_PER_MILLI,
                camera = camera.displayOrientedPose.toCameraPose(),
                tracking = tracking,
                surfaces = session::upwardSurfaces,
            )
            drawing = model.drawing(camera.toScanLens())
        },
        onGestureListener = null,
        // The screen asks for the permission and installs the AR services before, and explains the failures.
        permissionHandler = null,
        cameraPermissionOverlay = null,
        arCoreAvailabilityOverlay = null,
    ) {}
    // After the camera, so that it leaves before it and finds the session open.
    DisposableEffect(model) { onDispose { anchors.detach() } }
    drawing?.let { ScanOverlay(it, labels, Modifier.fillMaxSize()) }
}

private const val NANOS_PER_MILLI = 1_000_000L
