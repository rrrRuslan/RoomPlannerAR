package com.roomplannerar.core.data.connectivity

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class FakeNetworkSource(
    var current: NetworkEvent.Snapshot,
) : NetworkSource {
    val flow = MutableSharedFlow<NetworkEvent>(extraBufferCapacity = 16)

    override fun events(): Flow<NetworkEvent> = flow

    override fun snapshot() = current
}

internal class FakeMonitor(
    online: Boolean,
) : ConnectivityMonitor {
    val state = MutableStateFlow(online)
    var refreshCount = 0

    override val isOnline: StateFlow<Boolean> = state

    override fun refresh() {
        refreshCount++
    }
}

internal class FakeForeground(
    value: Boolean = true,
) : AppForegroundState {
    val state = MutableStateFlow(value)
    override val isForeground: StateFlow<Boolean> = state
}
