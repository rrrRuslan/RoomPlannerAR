package com.roomplannerar.ar_bridge

import android.app.Activity
import com.roomplannerar.core.ar.capability.ArServicesInstallResult
import com.roomplannerar.core.ar.capability.ArServicesInstaller
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Answers `installArServices` when the user is back from the ARCore dialog or Google Play. */
internal class ArServicesHandler(
    private val installer: ArServicesInstaller,
    private val scope: CoroutineScope,
) {
    private var job: Job? = null

    fun handle(
        activity: Activity?,
        result: MethodChannel.Result,
    ) {
        if (activity == null) {
            result.success(ArServicesInstallResult.FAILED.toWire())
            return
        }
        job =
            scope.launch {
                val outcome =
                    try {
                        installer.install(activity)
                    } catch (_: CancellationException) {
                        // Dart still waits for an answer.
                        ArServicesInstallResult.FAILED
                    }
                result.success(outcome.toWire())
            }
    }

    /** The activity is gone, so its return cannot be seen any more. */
    fun onActivityLost() {
        job?.cancel()
    }

    fun cancel() = scope.cancel()
}

/** Values are parsed by `lib/src/ar_services_install_result.dart`. */
internal fun ArServicesInstallResult.toWire(): String =
    when (this) {
        ArServicesInstallResult.READY -> "ready"
        ArServicesInstallResult.DECLINED -> "declined"
        ArServicesInstallResult.FAILED -> "failed"
        ArServicesInstallResult.OFFLINE -> "offline"
    }
