package com.roomplannerar.core.ar.capability

import android.content.Context
import android.util.Log
import com.google.ar.core.ArCoreApk.Availability
import com.google.ar.core.exceptions.UnavailableApkTooOldException
import com.google.ar.core.exceptions.UnavailableArcoreNotInstalledException
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableSdkTooOldException
import kotlinx.coroutines.CancellationException

/**
 * Reads the [DeviceCapabilityProfile]. Nothing is cached: every call checks the device again, so call it at launch,
 * before every entry into AR and on Retry. Show a loading state while it suspends.
 */
fun interface DeviceCapabilityChecker {
    suspend fun check(): DeviceCapabilityProfile
}

/**
 * [DeviceCapabilityChecker] on ARCore. Failures are part of the profile ([ArSupport.UNDETERMINED_ERROR]), not
 * exceptions.
 *
 * An app that declares `com.google.ar.core` = `required` never gets `UNKNOWN_*` or `UNSUPPORTED_*` from ARCore: it
 * assumes a compatible device and answers `SUPPORTED_*`. An incompatible device is then recognised only when a
 * session is created, that is with the services installed and the camera permission granted.
 */
class ArCoreCapabilityChecker internal constructor(
    private val arCore: ArCorePlatform,
    private val network: NetworkStatus,
    private val log: (String, Exception) -> Unit,
) : DeviceCapabilityChecker {
    constructor(context: Context) : this(
        arCore = AndroidArCorePlatform(context.applicationContext),
        network = AndroidNetworkStatus(context.applicationContext),
        log = { message, error -> Log.w("ArCapability", message, error) },
    )

    // ARCore and system services report failures as various runtime exceptions; none of them may crash the app.
    @Suppress("TooGenericExceptionCaught")
    override suspend fun check(): DeviceCapabilityProfile =
        try {
            when (arCore.availability()) {
                Availability.SUPPORTED_INSTALLED -> checkInstalled()

                Availability.SUPPORTED_NOT_INSTALLED -> supported(ArServicesState.NOT_INSTALLED)

                Availability.SUPPORTED_APK_TOO_OLD -> supported(ArServicesState.OUTDATED)

                Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE -> DeviceCapabilityProfile(ArSupport.UNSUPPORTED)

                Availability.UNKNOWN_CHECKING,
                Availability.UNKNOWN_TIMED_OUT,
                Availability.UNKNOWN_ERROR,
                -> undetermined()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("AR support check failed", e)
            DeviceCapabilityProfile(ArSupport.UNDETERMINED_ERROR)
        }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun checkInstalled(): DeviceCapabilityProfile {
        if (!arCore.hasCameraPermission()) return supported(ArServicesState.READY)
        return try {
            val depth = if (arCore.isDepthSupported()) DepthSupport.SUPPORTED else DepthSupport.UNSUPPORTED
            supported(ArServicesState.READY, depth)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("Depth check failed", e)
            when (e) {
                is UnavailableDeviceNotCompatibleException -> DeviceCapabilityProfile(ArSupport.UNSUPPORTED)

                is UnavailableArcoreNotInstalledException -> supported(ArServicesState.NOT_INSTALLED)

                is UnavailableApkTooOldException -> supported(ArServicesState.OUTDATED)

                is UnavailableSdkTooOldException -> DeviceCapabilityProfile(ArSupport.UNDETERMINED_ERROR)

                // AR itself is available; it works without depth.
                else -> supported(ArServicesState.READY)
            }
        }
    }

    private fun supported(
        services: ArServicesState,
        depth: DepthSupport = DepthSupport.UNKNOWN,
    ) = DeviceCapabilityProfile(ArSupport.SUPPORTED, services, depth)

    private fun undetermined() =
        DeviceCapabilityProfile(
            if (network.isOnline()) ArSupport.UNDETERMINED_ERROR else ArSupport.UNDETERMINED_OFFLINE,
        )
}
