package com.roomplannerar.core.data.connectivity

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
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

    /** Kept until the collector takes it, so a refresh at process start is not lost. */
    private val refreshRequests = Channel<Unit>(Channel.CONFLATED)

    override val isOnline: StateFlow<Boolean> = state.asStateFlow()

    init {
        // One collector applies platform events and refreshes. A refresh (null) reads the system state only when it
        // is applied: a snapshot taken earlier could overwrite a newer platform event.
        scope.launch {
            merge<NetworkEvent?>(source.events(), refreshRequests.receiveAsFlow().map { null }).collect { event ->
                state.value = tracker.reduce(event ?: source.snapshot())
            }
        }
    }

    override fun refresh() {
        refreshRequests.trySend(Unit)
    }
}
