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

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val messenger = flutterEngine.dartExecutor.binaryMessenger
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val main = Handler(Looper.getMainLooper())

        MethodChannel(messenger, "com.roomplannerar.flutter/connectivity")
            .setMethodCallHandler { call, result ->
                if (call.method == "current") result.success(hasValidatedInternet(manager))
                else result.notImplemented()
            }

        EventChannel(messenger, "com.roomplannerar.flutter/connectivity/events")
            .setStreamHandler(object : EventChannel.StreamHandler {
                override fun onListen(arguments: Any?, events: EventChannel.EventSink) {
                    val cb = object : ConnectivityManager.NetworkCallback() {
                        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                            main.post { events.success(isValidated(caps)) }
                        }

                        override fun onLost(network: Network) {
                            main.post { events.success(false) }
                        }
                    }
                    callback = cb
                    // Default network: a switch Wi-Fi -> mobile data is reported
                    // as the new default network, not as a loss.
                    manager.registerDefaultNetworkCallback(cb)
                }

                override fun onCancel(arguments: Any?) {
                    callback?.let { manager.unregisterNetworkCallback(it) }
                    callback = null
                }
            })
    }

    // Internet capability confirmed by the system (not just a transport):
    // a Wi-Fi behind an unauthenticated captive portal is not validated.
    private fun isValidated(caps: NetworkCapabilities): Boolean =
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

    private fun hasValidatedInternet(manager: ConnectivityManager): Boolean {
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return isValidated(caps)
    }
}
