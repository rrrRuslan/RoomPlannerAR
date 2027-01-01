package com.roomplannerar.ar_bridge

import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel

/**
 * The room scan for Dart. Android scans by corners (`android/core/ar`), which comes with task 5.4 of `add-room-scan`;
 * until then opening a scan answers "notSupported".
 *
 * TODO(KAN-29, task 5.4): the states of the guided scan through [onListen].
 */
internal class RoomScanHandler : EventChannel.StreamHandler {
    /** False for a method of another part of the plugin. */
    fun handle(
        method: String,
        result: MethodChannel.Result,
    ): Boolean {
        when (method) {
            "openScan" -> result.error("notSupported", "No room scan on Android yet", null)
            "startScan", "finishScan", "closeScan" -> result.success(null)
            else -> return false
        }
        return true
    }

    override fun onListen(
        arguments: Any?,
        events: EventChannel.EventSink?,
    ) = Unit

    override fun onCancel(arguments: Any?) = Unit
}
