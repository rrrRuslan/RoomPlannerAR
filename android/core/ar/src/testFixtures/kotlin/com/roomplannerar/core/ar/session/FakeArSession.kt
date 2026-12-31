package com.roomplannerar.core.ar.session

import com.roomplannerar.core.ar.placement.ArPlacementState
import com.roomplannerar.core.ar.placement.FakeArPlacement
import com.roomplannerar.core.ar.setup.SceneSetupState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [ArSession] without a camera. Commands move the steps like the real session and are recorded in [commands];
 * everything the phone decides (start, tracking, progress, failures) is set with [emit].
 *
 * Nothing happens by itself: after [scan] emit [SceneSetupState.Scanning] to end the instruction.
 */
class FakeArSession(
    initial: ArSessionState = ArSessionState.Starting,
    private var snapshot: ByteArray? = null,
) : ArSession {
    private val _state = MutableStateFlow(initial)
    override val state: StateFlow<ArSessionState> = _state.asStateFlow()

    override val placement = FakeArPlacement()

    /** Names of the called commands, in order. */
    val commands = mutableListOf<String>()

    var isClosed = false
        private set

    fun emit(state: ArSessionState) {
        if (isClosed) return
        if (state is ArSessionState.Failed) snapshot = null
        _state.value = state
    }

    /** A running session at [setup]. */
    fun emit(
        setup: SceneSetupState,
        tracking: ArTracking = ArTracking.NORMAL,
    ) = emit(ArSessionState.Running(tracking, setup))

    override fun scan() = command("scan") { if (it.canStart()) emit(SceneSetupState.Instruction, it.tracking) }

    override fun skip() = command("skip") { if (it.canStart()) emit(SceneSetupState.Scanning(), it.tracking) }

    override fun confirm() =
        command("confirm") {
            if (it.setup == SceneSetupState.Completed) emit(SceneSetupState.ReadyForPlacement, it.tracking)
        }

    override fun restart() =
        command("restart") {
            if (it.setup == SceneSetupState.Instruction || it.setup is SceneSetupState.Scanning) {
                snapshot = null
                emit(SceneSetupState.StartPosition(actionsEnabled = it.tracking == ArTracking.NORMAL), it.tracking)
            }
        }

    override fun retry() {
        commands += "retry"
        if (_state.value !is ArSessionState.Failed) return
        placement.emit(ArPlacementState())
        emit(ArSessionState.Starting)
    }

    override fun startViewSnapshot(): ByteArray? = snapshot

    override fun close() {
        commands += "close"
        snapshot = null
        isClosed = true
    }

    private fun command(
        name: String,
        change: (ArSessionState.Running) -> Unit,
    ) {
        commands += name
        (_state.value as? ArSessionState.Running)?.let(change)
    }

    private fun ArSessionState.Running.canStart() =
        (setup as? SceneSetupState.StartPosition)?.actionsEnabled == true
}
