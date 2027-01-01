package com.roomplannerar.core.ar.session

import com.roomplannerar.core.ar.placement.ArPlacementModel
import com.roomplannerar.core.ar.setup.CameraPose
import com.roomplannerar.core.ar.setup.ScanGrid
import com.roomplannerar.core.ar.setup.SceneSetup
import com.roomplannerar.core.ar.setup.SceneSetupState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [ArSession] without ARCore: joins the setup steps, the tracking and the failures. The AR view feeds it with the
 * `on...` functions. The same rules as `ArSessionModel.swift` in `ar_bridge`; change both together.
 */
@Suppress("TooManyFunctions") // One half is the public API, the other half belongs to the AR view.
internal class ArSessionModel : ArSession {
    private val _state = MutableStateFlow<ArSessionState>(ArSessionState.Starting)
    override val state: StateFlow<ArSessionState> = _state.asStateFlow()

    override val placement = ArPlacementModel()

    /** The start position has just been left: give the next camera image to [onSnapshot]. */
    var needsSnapshot = false
        private set

    /** The grid to draw, or null. */
    val grid: ScanGrid? get() = setup.grid

    private val setup = SceneSetup()
    private var snapshot: ByteArray? = null
    private var lastFrameMillis = 0L
    private var secondsWithoutFrames = 0
    private var isClosed = false

    private val isStopped get() = isClosed || _state.value is ArSessionState.Failed

    /**
     * Call each time before the camera starts: at the opening, after [retry] and on the return from the background,
     * where the user could take the permission back. When false, do not start the camera.
     */
    fun onCameraStarting(hasPermission: Boolean): Boolean {
        secondsWithoutFrames = 0
        if (!hasPermission) onFailed(ArSessionError.CAMERA_PERMISSION_DENIED)
        return !isStopped
    }

    /**
     * [timeMillis] is the time of the camera image: ARCore repeats the last frame, at first with the time 0, while
     * the camera gives nothing, and such a frame does not count. Without normal tracking [camera] is not used.
     */
    fun onFrame(
        timeMillis: Long,
        camera: CameraPose,
        tracking: ArTracking,
    ) {
        if (isStopped) return
        if (timeMillis > lastFrameMillis) {
            lastFrameMillis = timeMillis
            secondsWithoutFrames = 0
        } else if (_state.value == ArSessionState.Starting) {
            return
        }
        setup.onFrame(lastFrameMillis, camera.takeIf { tracking == ArTracking.NORMAL })
        publish(tracking)
    }

    /** JPEG of the camera image without the grid. */
    fun onSnapshot(jpeg: ByteArray) {
        if (needsSnapshot) snapshot = jpeg
        needsSnapshot = false
    }

    /**
     * Call when the AR view creates an ARCore session. When it is not the first one, for example after Android has
     * recreated the activity, the world has other coordinates and the grid would be in a wrong place: start again.
     */
    fun onWorldCreated() {
        if (isStopped) return
        // The clock of the new session may start from an earlier time.
        lastFrameMillis = 0
        if (_state.value !is ArSessionState.Running) return
        clear()
        placement.clear()
        publish(ArTracking.INITIALIZING)
    }

    /** Background or a call: the step and the progress stay, the tracking has to be found again. */
    fun onPaused() {
        secondsWithoutFrames = 0
        if (isClosed || _state.value !is ArSessionState.Running) return
        setup.onFrame(lastFrameMillis, null)
        publish(ArTracking.INITIALIZING)
    }

    /** Call every second while the camera has to work, not in the background: ARCore may not report a busy camera. */
    fun onSecond() {
        if (isStopped) return
        secondsWithoutFrames++
        if (secondsWithoutFrames < SECONDS_TO_WAIT_FOR_CAMERA) return
        val hasStarted = _state.value is ArSessionState.Running
        onFailed(if (hasStarted) ArSessionError.RUNTIME_FAILED else ArSessionError.CAMERA_UNAVAILABLE)
    }

    fun onFailed(error: ArSessionError) {
        if (isStopped) return
        clear()
        // The items stay until the retry: the error screen warns that it removes them.
        placement.onSession(isReady = false, isTracking = false)
        _state.value = ArSessionState.Failed(error)
    }

    override fun scan() = command(SceneSetup::scan)

    override fun skip() = command(SceneSetup::skip)

    override fun confirm() = command(SceneSetup::confirm)

    override fun restart() =
        command {
            it.restart()
            if (it.state.value is SceneSetupState.StartPosition) dropSnapshot()
        }

    override fun retry() {
        if (isClosed || _state.value !is ArSessionState.Failed) return
        lastFrameMillis = 0
        placement.clear()
        _state.value = ArSessionState.Starting
    }

    override fun startViewSnapshot(): ByteArray? = snapshot?.copyOf()

    override fun close() {
        isClosed = true
        clear()
        placement.onSession(isReady = false, isTracking = false)
        placement.clear()
    }

    private fun clear() {
        dropSnapshot()
        setup.reset()
    }

    private fun dropSnapshot() {
        snapshot = null
        needsSnapshot = false
    }

    private fun command(change: (SceneSetup) -> Unit) {
        val before = _state.value as? ArSessionState.Running ?: return
        if (isClosed) return
        change(setup)
        val hasLeftStart =
            before.setup is SceneSetupState.StartPosition && setup.state.value !is SceneSetupState.StartPosition
        if (hasLeftStart) needsSnapshot = true
        publish(before.tracking)
    }

    private fun publish(tracking: ArTracking) {
        val isReady = setup.state.value == SceneSetupState.ReadyForPlacement
        placement.onSession(isReady, isTracking = tracking == ArTracking.NORMAL)
        _state.value = ArSessionState.Running(tracking, setup.state.value)
    }

    private companion object {
        const val SECONDS_TO_WAIT_FOR_CAMERA = 10
    }
}
