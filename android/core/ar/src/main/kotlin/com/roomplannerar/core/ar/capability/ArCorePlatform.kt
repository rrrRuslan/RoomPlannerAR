package com.roomplannerar.core.ar.capability

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread
import kotlin.coroutines.resume

/** The ARCore calls behind [ArCoreCapabilityChecker]; faked in unit tests, real only on a physical device. */
internal interface ArCorePlatform {
    /** The final answer of ARCore; may query a remote service when ARCore is not installed. */
    suspend fun availability(): ArCoreApk.Availability

    fun hasCameraPermission(): Boolean

    /** Creates a short-lived session, so it needs installed AR services and the camera permission. */
    suspend fun isDepthSupported(): Boolean
}

internal fun interface NetworkStatus {
    fun isOnline(): Boolean
}

internal class AndroidArCorePlatform(
    private val context: Context,
) : ArCorePlatform {
    // The async variant waits for the remote query itself and never reports the transient UNKNOWN_CHECKING.
    override suspend fun availability(): ArCoreApk.Availability =
        suspendCancellableCoroutine { continuation ->
            ArCoreApk.getInstance().checkAvailabilityAsync(context) { continuation.resume(it) }
        }

    override fun hasCameraPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    override suspend fun isDepthSupported(): Boolean =
        withContext(Dispatchers.IO) {
            val session = Session(context)
            try {
                session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)
            } finally {
                // close() may take several seconds and does not block creating the next session.
                thread(name = "ar-capability-close") { session.close() }
            }
        }
}

/** Online only with confirmed internet access, as in `connectivity` ("Android network without internet access"). */
internal class AndroidNetworkStatus(
    private val context: Context,
) : NetworkStatus {
    override fun isOnline(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        return manager
            .getNetworkCapabilities(manager.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }
}
