package com.roomplannerar.flutter

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var sink: EventChannel.EventSink? = null
    private var connectivityManager: ConnectivityManager? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val messenger = flutterEngine.dartExecutor.binaryMessenger
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        connectivityManager = manager
        val main = Handler(Looper.getMainLooper())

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

    // Also called when the engine or activity goes away, so the callback does
    // not outlive the Flutter side.
    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        stopConnectivity()
        super.cleanUpFlutterEngine(flutterEngine)
    }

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
}
