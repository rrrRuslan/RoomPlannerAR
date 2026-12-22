package com.roomplannerar.core.data.connectivity

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/** The single source of the connection state for every screen. */
interface ConnectivityMonitor {
    /** True when the device has a network with confirmed internet access. */
    val isOnline: StateFlow<Boolean>

    /** Re-reads the system state; called when the app returns to the foreground. */
    fun refresh()
}

/** Whether the app is in the foreground (process level). */
interface AppForegroundState {
    val isForeground: StateFlow<Boolean>
}

/** Platform side of [ConnectivityMonitor]. */
interface NetworkSource {
    fun events(): Flow<NetworkEvent>

    fun snapshot(): NetworkEvent.Snapshot
}

class DefaultConnectivityMonitor(
    private val source: NetworkSource,
    scope: CoroutineScope,
) : ConnectivityMonitor {
    private val initial = source.snapshot()
    private val tracker = ConnectionTracker(initialOnline = false).also { it.reduce(initial) }
    private val state = MutableStateFlow(tracker.online)
    private val manual = MutableSharedFlow<NetworkEvent>(extraBufferCapacity = MANUAL_BUFFER)

    override val isOnline: StateFlow<Boolean> = state.asStateFlow()

    init {
        // One collector applies platform and manual events, so they are reduced in order.
        scope.launch { merge(source.events(), manual).collect { state.value = tracker.reduce(it) } }
    }

    override fun refresh() {
        manual.tryEmit(source.snapshot())
    }

    private companion object {
        const val MANUAL_BUFFER = 8
    }
}
