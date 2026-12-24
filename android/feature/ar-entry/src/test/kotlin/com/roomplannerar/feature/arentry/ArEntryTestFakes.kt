package com.roomplannerar.feature.arentry

import android.app.Activity
import com.roomplannerar.core.ar.capability.ArServicesInstallResult
import com.roomplannerar.core.ar.capability.ArServicesInstaller
import com.roomplannerar.core.ar.capability.ArServicesState
import com.roomplannerar.core.ar.capability.ArSupport
import com.roomplannerar.core.ar.capability.DepthSupport
import com.roomplannerar.core.ar.capability.DeviceCapabilityChecker
import com.roomplannerar.core.ar.capability.DeviceCapabilityProfile
import com.roomplannerar.core.data.flags.LocalFlag
import kotlinx.coroutines.CompletableDeferred

internal val ready = DeviceCapabilityProfile(ArSupport.SUPPORTED, ArServicesState.READY, DepthSupport.SUPPORTED)
internal val noDepth = ready.copy(depth = DepthSupport.UNSUPPORTED)

internal class FakeChecker(
    var profile: DeviceCapabilityProfile = ready,
) : DeviceCapabilityChecker {
    var checks = 0

    /** While set, the check has no answer yet. */
    var pending: CompletableDeferred<Unit>? = null

    override suspend fun check(): DeviceCapabilityProfile {
        checks++
        pending?.await()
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

internal class FakeInstaller(
    var result: ArServicesInstallResult = ArServicesInstallResult.READY,
) : ArServicesInstaller {
    var calls = 0

    /** While set, the user is still in the system window. */
    var pending: CompletableDeferred<Unit>? = null

    override suspend fun install(activity: Activity): ArServicesInstallResult {
        calls++
        pending?.await()
        return result
    }
}
