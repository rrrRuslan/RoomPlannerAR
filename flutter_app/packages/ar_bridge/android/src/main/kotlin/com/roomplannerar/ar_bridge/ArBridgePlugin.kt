package com.roomplannerar.ar_bridge

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.view.View
import com.roomplannerar.core.ar.capability.ArCoreCapabilityChecker
import com.roomplannerar.core.ar.capability.ArCoreServicesInstaller
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.embedding.engine.plugins.activity.ActivityAware
import io.flutter.embedding.engine.plugins.activity.ActivityPluginBinding
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.StandardMessageCodec
import io.flutter.plugin.platform.PlatformView
import io.flutter.plugin.platform.PlatformViewFactory
import kotlinx.coroutines.MainScope

/**
 * Android side of `ar_bridge`. The capability profile and the installation of the AR services come from
 * `android/core/ar`; the AR view and the session events are still stubs (TODO(ar-dev): `add-ar-session-setup`).
 * Channel names must match `lib/src/ar_bridge_channels.dart`.
 */
class ArBridgePlugin :
    FlutterPlugin,
    ActivityAware,
    MethodChannel.MethodCallHandler,
    EventChannel.StreamHandler {
    private var methodChannel: MethodChannel? = null
    private var eventChannel: EventChannel? = null
    private var eventSink: EventChannel.EventSink? = null
    private var capabilityProfile: CapabilityProfileHandler? = null
    private var arServices: ArServicesHandler? = null
    private var activity: Activity? = null

    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        capabilityProfile = CapabilityProfileHandler(ArCoreCapabilityChecker(binding.applicationContext), MainScope())
        arServices = ArServicesHandler(ArCoreServicesInstaller(binding.applicationContext), MainScope())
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
        capabilityProfile?.cancel()
        arServices?.cancel()
        capabilityProfile = null
        arServices = null
        methodChannel = null
        eventChannel = null
        eventSink = null
    }

    override fun onAttachedToActivity(binding: ActivityPluginBinding) {
        activity = binding.activity
    }

    override fun onReattachedToActivityForConfigChanges(binding: ActivityPluginBinding) = onAttachedToActivity(binding)

    override fun onDetachedFromActivityForConfigChanges() = onDetachedFromActivity()

    override fun onDetachedFromActivity() {
        activity = null
        arServices?.onActivityLost()
    }

    override fun onMethodCall(
        call: MethodCall,
        result: MethodChannel.Result,
    ) {
        when (call.method) {
            "getCapabilityProfile" -> capabilityProfile?.handle(result) ?: result.notImplemented()
            "installArServices" -> arServices?.handle(activity, result) ?: result.notImplemented()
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
