package com.roomplannerar.core.ar.placement

import com.roomplannerar.core.ar.setup.Vector3
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [ArPlacement] without a camera. Commands change the mode and send the events like the real one, in any step of the
 * setup, and are recorded in [commands]. What the phone or a touch decides is set with [finishLoading], [failLoading],
 * [aim], [select] and [emit].
 */
@Suppress("TooManyFunctions")
class FakeArPlacement(
    initial: ArPlacementState = ArPlacementState(),
) : ArPlacement {
    private val _state = MutableStateFlow(initial)
    override val state: StateFlow<ArPlacementState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<ArPlacementEvent>(extraBufferCapacity = 16)
    override val events: SharedFlow<ArPlacementEvent> = _events.asSharedFlow()

    /** Names of the called commands, in order. */
    val commands = mutableListOf<String>()

    fun emit(state: ArPlacementState) {
        _state.value = state
    }

    fun finishLoading() {
        val mode = _state.value.mode as? ArPlacementMode.Loading ?: return
        setMode(ArPlacementMode.Pending(mode.model, ReticleState.UNSUITABLE))
    }

    fun failLoading(error: ArModelError = ArModelError.NOT_SHOWN) {
        val mode = _state.value.mode as? ArPlacementMode.Loading ?: return
        setMode(ArPlacementMode.Idle)
        _events.tryEmit(ArPlacementEvent.LoadFailed(mode.model, error))
    }

    /** The reticle of the pending model. */
    fun aim(reticle: ReticleState) {
        (_state.value.mode as? ArPlacementMode.Pending)?.let { setMode(it.copy(reticle = reticle)) }
    }

    /** The user holds a finger on an item. */
    fun select(itemId: Int) {
        if (_state.value.mode == ArPlacementMode.Idle) setMode(ArPlacementMode.Selected(itemId))
    }

    override fun add(model: ArModel) {
        commands += "add"
        if (_state.value.mode == ArPlacementMode.Idle) setMode(ArPlacementMode.Loading(model))
    }

    override fun confirm(): Boolean {
        commands += "confirm"
        val mode = _state.value.mode as? ArPlacementMode.Pending
        if (mode?.reticle != ReticleState.READY) return false
        val items = _state.value.items
        val item = ArItem((items.maxOfOrNull { it.id } ?: 0) + 1, mode.model, ItemPose(Vector3(0.0, 0.0, 0.0), 0.0))
        _state.value = ArPlacementState(items = items + item)
        _events.tryEmit(ArPlacementEvent.Placed(item))
        return true
    }

    override fun cancel() {
        commands += "cancel"
        val model =
            when (val mode = _state.value.mode) {
                is ArPlacementMode.Loading -> mode.model
                is ArPlacementMode.Pending -> mode.model
                else -> return
            }
        setMode(ArPlacementMode.Idle)
        _events.tryEmit(ArPlacementEvent.Cancelled(model))
    }

    override fun done() {
        commands += "done"
        if (_state.value.mode is ArPlacementMode.Selected) setMode(ArPlacementMode.Idle)
    }

    override fun delete() {
        commands += "delete"
        val id = (_state.value.mode as? ArPlacementMode.Selected)?.itemId ?: return
        val (deleted, left) = _state.value.items.partition { it.id == id }
        _state.value = ArPlacementState(items = left)
        deleted.forEach { _events.tryEmit(ArPlacementEvent.Deleted(it)) }
    }

    private fun setMode(mode: ArPlacementMode) {
        _state.value = _state.value.copy(mode = mode)
    }
}
