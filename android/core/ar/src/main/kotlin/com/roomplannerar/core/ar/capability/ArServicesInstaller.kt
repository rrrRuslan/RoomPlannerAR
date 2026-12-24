package com.roomplannerar.core.ar.capability

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.ar.core.ArCoreApk
import com.google.ar.core.ArCoreApk.InstallStatus
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

enum class ArServicesInstallResult {
    /** Installed and up to date: enter AR. */
    READY,

    /** The user said no: explain that AR needs the services, the rest of the app keeps working. */
    DECLINED,

    /** Error state with Retry. */
    FAILED,

    /** Nothing was started: offline state with Retry. */
    OFFLINE,
}

/**
 * Installs or updates the AR services (Google Play Services for AR) with the user's consent, only through the ARCore
 * install flow on Google Play. Call it for [ArServicesState.NOT_INSTALLED] and [ArServicesState.OUTDATED], also on
 * Retry; the profile has to be read again afterwards.
 */
fun interface ArServicesInstaller {
    /**
     * Suspends while the user is in the system dialog or in Google Play and returns when they are back in [activity].
     * Call on the main thread, in a scope that ends with [activity].
     */
    suspend fun install(activity: Activity): ArServicesInstallResult
}

class ArCoreServicesInstaller internal constructor(
    private val network: NetworkStatus,
    private val request: (Activity, userRequested: Boolean) -> InstallStatus,
    private val awaitReturn: suspend (Activity) -> Unit,
    private val log: (String, Exception) -> Unit,
) : ArServicesInstaller {
    constructor(context: Context) : this(
        network = AndroidNetworkStatus(context.applicationContext),
        request = ::requestInstall,
        awaitReturn = ::awaitResume,
        log = { message, error -> Log.w("ArServices", message, error) },
    )

    // ARCore reports failures as checked and as runtime exceptions; none of them may crash the app.
    @Suppress("TooGenericExceptionCaught")
    override suspend fun install(activity: Activity): ArServicesInstallResult {
        if (!network.isOnline()) return ArServicesInstallResult.OFFLINE
        return try {
            // True shows the dialog again after an earlier refusal; false only asks how the request ended.
            var status = request(activity, true)
            while (status == InstallStatus.INSTALL_REQUESTED) {
                awaitReturn(activity)
                status = request(activity, false)
            }
            ArServicesInstallResult.READY
        } catch (e: CancellationException) {
            throw e
        } catch (_: UnavailableUserDeclinedInstallationException) {
            ArServicesInstallResult.DECLINED
        } catch (e: Exception) {
            log("AR services were not installed", e)
            ArServicesInstallResult.FAILED
        }
    }
}

/**
 * OPTIONAL keeps the refusal button (an "AR Required" app gets REQUIRED by default), because designs and scans can be
 * viewed without AR.
 */
private fun requestInstall(
    activity: Activity,
    userRequested: Boolean,
): InstallStatus =
    ArCoreApk.getInstance().requestInstall(
        activity,
        userRequested,
        ArCoreApk.InstallBehavior.OPTIONAL,
        ArCoreApk.UserMessageType.FEATURE,
    )

/** ARCore pauses the activity for its dialog and Google Play; the next resume means that the user is back. */
private suspend fun awaitResume(activity: Activity) =
    suspendCancellableCoroutine { continuation ->
        val callbacks =
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) {
                    activity.unregisterActivityLifecycleCallbacks(this)
                    if (continuation.isActive) continuation.resume(Unit)
                }

                override fun onActivityCreated(
                    activity: Activity,
                    savedInstanceState: Bundle?,
                ) = Unit

                override fun onActivityStarted(activity: Activity) = Unit

                override fun onActivityPaused(activity: Activity) = Unit

                override fun onActivityStopped(activity: Activity) = Unit

                override fun onActivitySaveInstanceState(
                    activity: Activity,
                    outState: Bundle,
                ) = Unit

                override fun onActivityDestroyed(activity: Activity) = Unit
            }
        activity.registerActivityLifecycleCallbacks(callbacks)
        continuation.invokeOnCancellation { activity.unregisterActivityLifecycleCallbacks(callbacks) }
    }
