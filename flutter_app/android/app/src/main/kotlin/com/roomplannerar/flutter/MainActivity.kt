package com.roomplannerar.flutter

import android.Manifest
import android.app.LocaleManager
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel
import java.util.Locale

class MainActivity : FlutterActivity() {
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var sink: EventChannel.EventSink? = null
    private var connectivityManager: ConnectivityManager? = null
    private var cameraRequest: MethodChannel.Result? = null
    private val videoDevice = VideoDeviceChannels(this)

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val messenger = flutterEngine.dartExecutor.binaryMessenger
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        connectivityManager = manager
        val main = Handler(Looper.getMainLooper())
        videoDevice.register(messenger)

        // System "Back" on the launch screens minimises the app instead of
        // finishing the activity (spec app-launch, "Android back on launch
        // screens"): the same state is there after the return.
        MethodChannel(messenger, "com.roomplannerar.flutter/app")
            .setMethodCallHandler { call, result ->
                if (call.method == "moveTaskToBack") {
                    moveTaskToBack(true)
                    result.success(null)
                } else {
                    result.notImplemented()
                }
            }

        MethodChannel(messenger, "com.roomplannerar.flutter/storage")
            .setMethodCallHandler { call, result ->
                if (call.method == "noBackupDirectory") {
                    result.success(noBackupFilesDir.absolutePath)
                } else {
                    result.notImplemented()
                }
            }

        MethodChannel(messenger, "com.roomplannerar.flutter/permissions")
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "cameraFacts" -> result.success(cameraFacts())
                    "requestCamera" -> requestCamera(result)
                    "openSettings" -> result.success(openAppSettings())
                    else -> result.notImplemented()
                }
            }

        MethodChannel(messenger, "com.roomplannerar.flutter/device_settings")
            .setMethodCallHandler { call, result ->
                if (call.method == "read") {
                    result.success(
                        mapOf(
                            "region" to systemLocale().country,
                            "use24HourFormat" to DateFormat.is24HourFormat(systemLocaleContext()),
                            "measurementSystem" to measurementSystem(),
                        ),
                    )
                } else {
                    result.notImplemented()
                }
            }

        MethodChannel(messenger, "com.roomplannerar.flutter/connectivity")
            .setMethodCallHandler { call, result ->
                if (call.method == "current") result.success(hasValidatedInternet(manager))
                else result.notImplemented()
            }

        EventChannel(messenger, "com.roomplannerar.flutter/connectivity/events")
            .setStreamHandler(object : EventChannel.StreamHandler {
                override fun onListen(arguments: Any?, events: EventChannel.EventSink) {
                    stopConnectivity()
                    sink = events
                    val cb = object : ConnectivityManager.NetworkCallback() {
                        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                            emit(events, isValidated(caps))
                        }

                        override fun onLost(network: Network) {
                            // A late onLost of an old network must not report
                            // "offline" when a new one is already usable. The
                            // system may still list the lost network as active,
                            // so it is not counted.
                            emit(events, hasValidatedInternet(manager, except = network))
                        }

                        private fun emit(target: EventChannel.EventSink, online: Boolean) {
                            // Never send into a sink that was cancelled or replaced.
                            main.post { if (sink === target) target.success(online) }
                        }
                    }
                    callback = cb
                    // Default network: a switch Wi-Fi -> mobile data is reported
                    // as the new default network, not as a loss.
                    manager.registerDefaultNetworkCallback(cb)
                }

                override fun onCancel(arguments: Any?) = stopConnectivity()
            })
    }

    private fun cameraFacts(): Map<String, Boolean> {
        val permission = Manifest.permission.CAMERA
        val policy = getSystemService(DevicePolicyManager::class.java)
        return mapOf(
            "granted" to (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED),
            "rationale" to shouldShowRequestPermissionRationale(permission),
            "restricted" to
                (policy?.getCameraDisabled(null) == true ||
                    packageManager.isPermissionRevokedByPolicy(permission, packageName)),
        )
    }

    private fun requestCamera(result: MethodChannel.Result) {
        // One request at a time: a second caller learns what is true now.
        if (cameraRequest != null) {
            result.success(cameraFacts())
            return
        }
        cameraRequest = result
        requestPermissions(arrayOf(Manifest.permission.CAMERA), CAMERA_REQUEST)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != CAMERA_REQUEST) return
        cameraRequest?.success(cameraFacts())
        cameraRequest = null
    }

    private fun openAppSettings(): Boolean =
        try {
            val page = Uri.fromParts("package", packageName, null)
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, page))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }

    // Also called when the engine or activity goes away, so the callback does
    // not outlive the Flutter side.
    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        stopConnectivity()
        // Nothing would answer a request of an engine that is gone, and a new
        // one could not start its own.
        cameraRequest?.success(cameraFacts())
        cameraRequest = null
        videoDevice.release()
        super.cleanUpFlutterEngine(flutterEngine)
    }

    // The device locale, not the per-app language (spec localization). From
    // Android 13 the system settings can give the app its own language, and
    // only LocaleManager.getSystemLocales() is documented to ignore it; such
    // a language ("en" from locales_config) would drop the device region.
    private fun systemLocale(): Locale {
        val locales =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                getSystemService(LocaleManager::class.java).systemLocales
            } else {
                Resources.getSystem().configuration.locales
            }
        // An unknown region (en-001) is better than a crash on an empty list.
        return if (locales.isEmpty) Locale.ROOT else locales[0]
    }

    // The measurement system of the regional preferences (Android 14+), which
    // the system keeps in the locale. Null leaves it to the region.
    private fun measurementSystem(): String? =
        when (systemLocale().getUnicodeLocaleType("ms")) {
            "ussystem" -> "us"
            "metric" -> "metric"
            "uksystem" -> "uk"
            else -> null
        }

    // Without a chosen 12/24h setting, is24HourFormat() decides by the locale
    // of its context, and the Activity has the per-app language.
    private fun systemLocaleContext(): Context =
        createConfigurationContext(
            Configuration(resources.configuration).apply { setLocale(systemLocale()) },
        )

    private fun stopConnectivity() {
        sink = null
        callback?.let {
            try {
                connectivityManager?.unregisterNetworkCallback(it)
            } catch (_: IllegalArgumentException) {
                // Already unregistered.
            }
        }
        callback = null
    }

    // Internet capability confirmed by the system (not just a transport):
    // a Wi-Fi behind an unauthenticated captive portal is not validated.
    private fun isValidated(caps: NetworkCapabilities): Boolean =
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

    private fun hasValidatedInternet(
        manager: ConnectivityManager,
        except: Network? = null,
    ): Boolean {
        val network = manager.activeNetwork ?: return false
        if (network == except) return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return isValidated(caps)
    }

    private companion object {
        const val CAMERA_REQUEST = 1
    }
}
