package com.roomplannerar.core.ar.view

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.google.ar.core.CameraConfig
import com.google.ar.core.CameraConfigFilter
import com.google.ar.core.Config
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.roomplannerar.core.ar.session.ArSession
import com.roomplannerar.core.ar.session.ArSessionModel
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.ar.session.arTracking
import com.roomplannerar.core.ar.session.toArSessionError
import com.roomplannerar.core.ar.setup.CameraPose
import com.roomplannerar.core.ar.setup.Vector3
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.ar.arcore.cameraImage
import kotlinx.coroutines.delay
import java.util.EnumSet

/**
 * The camera, the scan grid and the placed models of [session], from `ArSessionFactory`; black without a camera, also
 * with a fake session. Everything else on the screen, and every touch outside the models, belongs to the caller.
 *
 * Keep it in the composition as long as the AR screen is open, also under "Starting" and the error: it runs the
 * session, pauses it in the background and keeps the screen on.
 */
@Composable
fun ArSessionView(
    session: ArSession,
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
        if (session is ArSessionModel && isCameraAllowed(session)) Camera(session)
        // On top of the camera, so that SceneView gets no touches; those outside the models go on to the parents.
        val touches = if (session is ArSessionModel) Modifier.itemGestures(session.placement) else Modifier.noGestures()
        Box(Modifier.fillMaxSize().then(touches))
    }
}

private fun Modifier.noGestures() = pointerInput(Unit) {}

/** Follows the lifecycle of the screen; false after a failure, until the retry. */
@Composable
internal fun isCameraAllowed(model: ArSessionModel): Boolean {
    val state by model.state.collectAsState()
    val hasFailed = state is ArSessionState.Failed
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var isAllowed by remember(model) { mutableStateOf(false) }
    LifecycleResumeEffect(model, hasFailed) {
        val permission = context.checkSelfPermission(Manifest.permission.CAMERA)
        isAllowed = model.onCameraStarting(hasPermission = permission == PackageManager.PERMISSION_GRANTED)
        onPauseOrDispose { model.onPaused() }
    }
    LaunchedEffect(model, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(SECOND_MILLIS)
                model.onSecond()
            }
        }
    }
    return isAllowed && !hasFailed
}

@Composable
private fun Camera(model: ArSessionModel) {
    val view = LocalView.current
    var grid by remember(model) { mutableStateOf(model.grid) }
    var coveredCount by remember(model) { mutableIntStateOf(0) }
    var anchors by remember(model) { mutableStateOf(ItemAnchors()) }
    ARSceneView(
        modifier = Modifier.fillMaxSize(),
        sessionCameraConfig = ::cameraConfig,
        planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL,
        depthMode = Config.DepthMode.DISABLED,
        planeDepthOcclusion = false,
        planeRenderer = false,
        onSessionCreated = {
            anchors = ItemAnchors()
            model.onWorldCreated()
        },
        onSessionFailed = { exception ->
            model.onFailed(exception.toArSessionError(wasRunning = model.state.value is ArSessionState.Running))
        },
        onSessionUpdated = { session, frame ->
            val camera = frame.camera
            model.onFrame(
                timeMillis = frame.timestamp / NANOS_PER_MILLI,
                camera = camera.displayOrientedPose.toCameraPose(),
                tracking = arTracking(camera.trackingState, camera.trackingFailureReason),
            )
            if (model.placement.isWorking) {
                anchors.update(session, model.placement)
                model.placement.onFrame(frame.timestamp / NANOS_PER_MILLI, camera.toCameraView(), session::surfaces)
            }
            grid = model.grid
            coveredCount = model.grid?.coveredCount ?: 0
            if (model.needsSnapshot) {
                frame.cameraImage()?.use { image ->
                    image.toJpeg(imageRotation(view, session.cameraConfig.cameraId))?.let(model::onSnapshot)
                }
            }
        },
        onGestureListener = null,
        // The screen asks for the permission and installs the AR services before, and explains the failures.
        permissionHandler = null,
        cameraPermissionOverlay = null,
        arCoreAvailabilityOverlay = null,
    ) {
        grid?.let { ScanGridNode(it, coveredCount) }
        PlacementNode(model.placement)
    }
}

/** The sharpest picture on the screen. The other image, for ARCore and the start view snapshot, may be small. */
internal fun cameraConfig(session: Session): CameraConfig {
    val filter =
        CameraConfigFilter(session)
            .setFacingDirection(CameraConfig.FacingDirection.BACK)
            .setTargetFps(EnumSet.of(CameraConfig.TargetFps.TARGET_FPS_30))
    return session
        .getSupportedCameraConfigs(filter)
        .minWithOrNull(
            compareBy({ -it.textureSize.width * it.textureSize.height }, { it.imageSize.width * it.imageSize.height }),
        ) ?: session.cameraConfig
}

/** `displayOrientedPose`: X to the right edge of the screen, Y to its top edge, -Z into the room. */
internal fun Pose.toCameraPose() =
    CameraPose(
        position = Vector3(tx().toDouble(), ty().toDouble(), tz().toDouble()),
        forward = zAxis.toVector() * -1.0,
        up = yAxis.toVector(),
    )

internal fun FloatArray.toVector() = Vector3(this[0].toDouble(), this[1].toDouble(), this[2].toDouble())

private const val SECOND_MILLIS = 1_000L
private const val NANOS_PER_MILLI = 1_000_000L
