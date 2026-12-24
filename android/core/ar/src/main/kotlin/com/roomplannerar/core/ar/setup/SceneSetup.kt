package com.roomplannerar.core.ar.setup

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Steps of a new design after the AR session has started, up to "Ready for placement" (`ar-session-setup`). */
sealed interface SceneSetupState {
    /** "Stand in the centre of the room". Scan and Skip work only while [actionsEnabled]. */
    data class StartPosition(
        val actionsEnabled: Boolean = false,
    ) : SceneSetupState

    /** How to move the phone, before the grid appears; the progress is 0 %. */
    data object Instruction : SceneSetupState

    data class Scanning(
        val progressPercent: Int = 0,
        val gridHint: GridHint = GridHint.NONE,
    ) : SceneSetupState

    /** "Success", waits for OK. */
    data object Completed : SceneSetupState

    data object ReadyForPlacement : SceneSetupState
}

/** What to show while the centre of the screen is off the grid. A tracking hint, when there is one, goes first. */
enum class GridHint {
    NONE,

    /** Look at the part that is already scanned. */
    LOOK_AT_SCANNED_AREA,

    /** The same, and offer Restart. */
    OFFER_RESTART,
}

/**
 * Prepares the scene of a new design: start position, instruction, surroundings scan. Pure logic without ARCore
 * types; iOS repeats it and both are checked by `src/test/resources/scene_setup.json`.
 *
 * Lives as long as the AR screen, so the step and the progress survive the background. Not thread-safe: call
 * everything on one thread. Actions that do not fit the current step do nothing.
 */
class SceneSetup {
    private val _state = MutableStateFlow<SceneSetupState>(SceneSetupState.StartPosition())
    val state: StateFlow<SceneSetupState> = _state.asStateFlow()

    /** The grid to draw, only while [SceneSetupState.Scanning]. Its covered cells change between frames. */
    var grid: ScanGrid? = null
        private set

    private var camera: CameraPose? = null
    private var now = 0L
    private var instructionMillis = 0L
    private var lastAim: GridPoint? = null
    private var offGridMillis = 0L

    /**
     * Call for every camera frame, and once with a null [camera] when the session pauses. Null means that tracking
     * is not established: nothing is counted then. [timeMillis] is any monotonic clock.
     */
    fun onFrame(
        timeMillis: Long,
        camera: CameraPose?,
    ) {
        val elapsed = if (this.camera != null && camera != null) timeMillis - now else 0L
        this.camera = camera
        now = timeMillis
        when (val current = _state.value) {
            is SceneSetupState.StartPosition -> {
                _state.value = SceneSetupState.StartPosition(actionsEnabled = camera != null)
            }

            SceneSetupState.Instruction -> {
                instructionMillis += elapsed
                if (camera != null && instructionMillis >= INSTRUCTION_MILLIS) showGrid(camera)
            }

            is SceneSetupState.Scanning -> {
                if (camera == null) lastAim = null else scan(current, camera, elapsed)
            }

            SceneSetupState.Completed, SceneSetupState.ReadyForPlacement -> {}
        }
    }

    /** Shows the instruction for [INSTRUCTION_MILLIS] of established tracking, then the grid. */
    fun scan() {
        if (!canStart()) return
        instructionMillis = 0
        _state.value = SceneSetupState.Instruction
    }

    /** Shows the grid at once. */
    fun skip() {
        if (canStart()) camera?.let(::showGrid)
    }

    /** OK after "Success". */
    fun confirm() {
        if (_state.value == SceneSetupState.Completed) _state.value = SceneSetupState.ReadyForPlacement
    }

    /** The user goes back to the start position with 0 %. Not after "Success": the editor has no restart. */
    fun restart() {
        val current = _state.value
        if (current != SceneSetupState.Instruction && current !is SceneSetupState.Scanning) return
        grid = null
        _state.value = SceneSetupState.StartPosition(actionsEnabled = camera != null)
    }

    /** For a new AR session: the start position from any step. The earlier camera poses mean nothing there. */
    fun reset() {
        camera = null
        grid = null
        _state.value = SceneSetupState.StartPosition()
    }

    private fun canStart() = (_state.value as? SceneSetupState.StartPosition)?.actionsEnabled == true

    private fun showGrid(camera: CameraPose) {
        grid = ScanGrid.inFrontOf(camera)
        lastAim = null
        offGridMillis = 0
        _state.value = SceneSetupState.Scanning()
    }

    private fun scan(
        current: SceneSetupState.Scanning,
        camera: CameraPose,
        elapsedMillis: Long,
    ) {
        val grid = checkNotNull(grid)
        val aim = grid.aim(camera)
        if (aim == null) {
            offGridMillis += elapsedMillis
        } else {
            offGridMillis = 0
            grid.cover(from = lastAim ?: aim, to = aim)
        }
        lastAim = aim
        if (grid.progress >= 1.0) {
            this.grid = null
            _state.value = SceneSetupState.Completed
        } else {
            _state.value = current.copy(progressPercent = (grid.progress * PERCENT).toInt(), gridHint = gridHint())
        }
    }

    private fun gridHint() =
        when {
            offGridMillis >= RESTART_AFTER_MILLIS -> GridHint.OFFER_RESTART
            offGridMillis >= HINT_AFTER_MILLIS -> GridHint.LOOK_AT_SCANNED_AREA
            else -> GridHint.NONE
        }

    private companion object {
        const val INSTRUCTION_MILLIS = 5_000L
        const val HINT_AFTER_MILLIS = 3_000L
        const val RESTART_AFTER_MILLIS = HINT_AFTER_MILLIS + 10_000L
        const val PERCENT = 100
    }
}
