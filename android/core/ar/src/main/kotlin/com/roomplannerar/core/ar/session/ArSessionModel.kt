package com.roomplannerar.core.ar.session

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

    /** Set by the AR view: JPEG of the current camera image without the grid. */
    var takeSnapshot: () -> ByteArray? = { null }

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
        _state.value = ArSessionState.Failed(error)
    }

    override fun scan() = command(SceneSetup::scan)

    override fun skip() = command(SceneSetup::skip)

    override fun confirm() = command(SceneSetup::confirm)

    override fun restart() {
        snapshot = null
        command(SceneSetup::restart)
    }

    override fun retry() {
        if (!isClosed && _state.value is ArSessionState.Failed) _state.value = ArSessionState.Starting
    }

    override fun startViewSnapshot(): ByteArray? = snapshot

    override fun close() {
        isClosed = true
        takeSnapshot = { null }
        clear()
    }

    private fun clear() {
        snapshot = null
        setup.restart()
    }

    private fun command(change: (SceneSetup) -> Unit) {
        val before = _state.value as? ArSessionState.Running ?: return
        if (isClosed) return
        change(setup)
        val hasLeftStart =
            before.setup is SceneSetupState.StartPosition && setup.state.value !is SceneSetupState.StartPosition
        if (hasLeftStart) snapshot = takeSnapshot()
        publish(before.tracking)
    }

    private fun publish(tracking: ArTracking) {
        _state.value = ArSessionState.Running(tracking, setup.state.value)
    }

    private companion object {
        const val SECONDS_TO_WAIT_FOR_CAMERA = 10
    }
}
