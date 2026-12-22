package com.roomplannerar.ar_bridge

import com.roomplannerar.core.ar.capability.ArServicesState
import com.roomplannerar.core.ar.capability.ArSupport
import com.roomplannerar.core.ar.capability.DepthSupport
import com.roomplannerar.core.ar.capability.DeviceCapabilityChecker
import com.roomplannerar.core.ar.capability.DeviceCapabilityProfile
import com.roomplannerar.core.ar.capability.ScanMethod
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Answers `getCapabilityProfile` with a fresh profile per call: one map, or an error if it cannot be read. */
internal class CapabilityProfileHandler(
    private val checker: DeviceCapabilityChecker,
    private val scope: CoroutineScope,
) {
    @Suppress("TooGenericExceptionCaught")
    fun handle(result: MethodChannel.Result) {
        scope.launch {
            try {
                result.success(checker.check().toWire())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                result.error(ERROR_CODE, e.message, null)
            }
        }
    }

    fun cancel() = scope.cancel()

    companion object {
        const val ERROR_CODE = "CAPABILITY_PROFILE_UNAVAILABLE"
    }
}

/** Values are parsed by `lib/src/device_capability_profile.dart`; shared examples: `test/fixtures/`. */
internal fun DeviceCapabilityProfile.toWire(): Map<String, Any> =
    mapOf(
        "arSupport" to
            when (arSupport) {
                ArSupport.SUPPORTED -> "supported"
                ArSupport.UNSUPPORTED -> "unsupported"
                ArSupport.UNDETERMINED_OFFLINE -> "undeterminedOffline"
                ArSupport.UNDETERMINED_ERROR -> "undeterminedError"
            },
        "arServices" to
            when (arServices) {
                ArServicesState.READY -> "ready"
                ArServicesState.NOT_INSTALLED -> "notInstalled"
                ArServicesState.OUTDATED -> "outdated"
                ArServicesState.UNKNOWN -> "unknown"
            },
        "depth" to
            when (depth) {
                DepthSupport.SUPPORTED -> "supported"
                DepthSupport.UNSUPPORTED -> "unsupported"
                DepthSupport.UNKNOWN -> "unknown"
            },
        "designs" to designsAvailable,
        "scanMethods" to
            scanMethods.map {
                when (it) {
                    ScanMethod.GUIDED_CORNERS -> "guidedCorners"
                }
            },
        "occlusion" to occlusionAvailable,
    )
