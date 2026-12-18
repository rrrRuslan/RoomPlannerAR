package com.roomplannerar.core.ar

import com.roomplannerar.core.ar.availability.ArAvailability
import com.roomplannerar.core.ar.availability.ArAvailabilityChecker
import com.roomplannerar.core.ar.session.ArSession
import com.roomplannerar.core.ar.session.ArSessionError
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.ar.session.TrackingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Test double of [ArSession]: starts synchronously, tracking is driven by [emitTracking]. */
class FakeArSession(
    private val startError: ArSessionError? = null,
) : ArSession {
    private val _state = MutableStateFlow<ArSessionState>(ArSessionState.Idle)
    private val _trackingState = MutableStateFlow<TrackingState>(TrackingState.NotTracking)

    override val state: StateFlow<ArSessionState> = _state
    override val trackingState: StateFlow<TrackingState> = _trackingState

    override fun start() {
        check(_state.value != ArSessionState.Closed) { "Session is closed" }
        _state.value = ArSessionState.Starting
        _state.value = startError?.let(ArSessionState::Failed) ?: ArSessionState.Running
    }

    override fun pause() {
        _state.value = ArSessionState.Paused
        _trackingState.value = TrackingState.NotTracking
    }

    override fun close() {
        _state.value = ArSessionState.Closed
        _trackingState.value = TrackingState.NotTracking
    }

    fun emitTracking(tracking: TrackingState) {
        check(_state.value == ArSessionState.Running) { "Tracking needs a running session" }
        _trackingState.value = tracking
    }
}

class FakeArAvailabilityChecker(
    var result: ArAvailability = ArAvailability.SUPPORTED,
) : ArAvailabilityChecker {
    var checks = 0
        private set

    override suspend fun check(): ArAvailability {
        checks++
        return result
    }
}
