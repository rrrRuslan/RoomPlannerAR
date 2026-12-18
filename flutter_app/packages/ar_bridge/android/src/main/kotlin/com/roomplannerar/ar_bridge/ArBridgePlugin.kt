package com.roomplannerar.ar_bridge

import android.content.Context
import android.graphics.Color
import android.view.View
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.StandardMessageCodec
import io.flutter.plugin.platform.PlatformView
import io.flutter.plugin.platform.PlatformViewFactory

/**
 * Android side of `ar_bridge` (stub).
 *
 * TODO(ar-dev): delegate to the shared Kotlin module `android/core/ar`
 * (ARCore + SceneView) once it exists: ARCore availability via
 * `ArCoreApk.checkAvailability`, scanning support per ADR-006, the AR view and
 * session events. Until then both capability checks report `false`.
 * Channel names must match `lib/src/ar_bridge_channels.dart`.
 */
class ArBridgePlugin :
    FlutterPlugin,
    MethodChannel.MethodCallHandler,
    EventChannel.StreamHandler {
    private var methodChannel: MethodChannel? = null
    private var eventChannel: EventChannel? = null
    private var eventSink: EventChannel.EventSink? = null

    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        methodChannel =
            MethodChannel(binding.binaryMessenger, METHOD_CHANNEL).also {
                it.setMethodCallHandler(this)
            }
        eventChannel =
            EventChannel(binding.binaryMessenger, EVENT_CHANNEL).also {
                it.setStreamHandler(this)
            }
        binding.platformViewRegistry.registerViewFactory(AR_VIEW_TYPE, ArViewFactory())
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        methodChannel?.setMethodCallHandler(null)
        eventChannel?.setStreamHandler(null)
        methodChannel = null
        eventChannel = null
        eventSink = null
    }

    override fun onMethodCall(
        call: MethodCall,
        result: MethodChannel.Result,
    ) {
        when (call.method) {
            // TODO(ar-dev): ArCoreApk.checkAvailability via android/core/ar.
            "isArSupported" -> result.success(false)
            // TODO(ar-dev): depends on the scanning strategy (ADR-006).
            "isScanningSupported" -> result.success(false)
            else -> result.notImplemented()
        }
    }

    override fun onListen(
        arguments: Any?,
        events: EventChannel.EventSink?,
    ) {
        // No session yet: events ({"state": <wire name>}) are sent once
        // android/core/ar drives a real session.
        eventSink = events
    }

    override fun onCancel(arguments: Any?) {
        eventSink = null
    }

    private class ArViewFactory : PlatformViewFactory(StandardMessageCodec.INSTANCE) {
        override fun create(
            context: Context,
            viewId: Int,
            args: Any?,
        ): PlatformView = StubArView(context)
    }

    /** Placeholder until the SceneView-based AR view from android/core/ar. */
    private class StubArView(
        context: Context,
    ) : PlatformView {
        private val view = View(context).apply { setBackgroundColor(Color.BLACK) }

        override fun getView(): View = view

        override fun dispose() = Unit
    }

    companion object {
        const val METHOD_CHANNEL = "com.roomplannerar.ar_bridge/methods"
        const val EVENT_CHANNEL = "com.roomplannerar.ar_bridge/session_events"
        const val AR_VIEW_TYPE = "com.roomplannerar.ar_bridge/ar_view"
    }
}
