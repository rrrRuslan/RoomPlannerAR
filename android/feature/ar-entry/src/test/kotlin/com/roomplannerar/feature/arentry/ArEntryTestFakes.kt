package com.roomplannerar.feature.arentry

import com.roomplannerar.core.ar.capability.ArServicesState
import com.roomplannerar.core.ar.capability.ArSupport
import com.roomplannerar.core.ar.capability.DepthSupport
import com.roomplannerar.core.ar.capability.DeviceCapabilityChecker
import com.roomplannerar.core.ar.capability.DeviceCapabilityProfile
import com.roomplannerar.core.data.connectivity.ConnectivityMonitor
import com.roomplannerar.core.data.flags.LocalFlag
import kotlinx.coroutines.flow.MutableStateFlow

internal val ready = DeviceCapabilityProfile(ArSupport.SUPPORTED, ArServicesState.READY, DepthSupport.SUPPORTED)
internal val noDepth = ready.copy(depth = DepthSupport.UNSUPPORTED)

internal class FakeChecker(
    var profile: DeviceCapabilityProfile = ready,
) : DeviceCapabilityChecker {
    var checks = 0

    override suspend fun check(): DeviceCapabilityProfile {
        checks++
        return profile
    }
}

internal class FakeFlag : LocalFlag {
    private var value = false

    override fun isSet() = value

    override fun set(value: Boolean) {
        this.value = value
    }
}

internal class FakeConnectivity : ConnectivityMonitor {
    override val isOnline = MutableStateFlow(true)

    override fun refresh() = Unit
}
