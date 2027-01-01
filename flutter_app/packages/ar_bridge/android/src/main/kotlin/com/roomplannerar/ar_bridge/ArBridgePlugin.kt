package com.roomplannerar.ar_bridge

import android.app.Activity
import com.roomplannerar.core.ar.capability.ArCoreCapabilityChecker
import com.roomplannerar.core.ar.capability.ArCoreServicesInstaller
import com.roomplannerar.core.ar.modelfile.GlbFileChecker
import com.roomplannerar.core.ar.scan.RoomScanModel
import com.roomplannerar.core.ar.session.ArSessionModel
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.embedding.engine.plugins.activity.ActivityAware
import io.flutter.embedding.engine.plugins.activity.ActivityPluginBinding
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope

/**
 * Android side of `ar_bridge`: passes calls, session states and the AR view between Dart and `android/core/ar`.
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
    private var modelFiles: ModelFileHandler? = null
    private var arSession: ArSessionHandler? = null
    private var arEditor: ArEditorHandler? = null
    private var scanEventChannel: EventChannel? = null
    private val roomScan = RoomScanHandler({ RoomScanModel(it) }, CoroutineScope(Dispatchers.Main.immediate))
    private var activity: Activity? = null

    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        capabilityProfile = CapabilityProfileHandler(ArCoreCapabilityChecker(binding.applicationContext), MainScope())
        arServices = ArServicesHandler(ArCoreServicesInstaller(binding.applicationContext), MainScope())
        modelFiles = ModelFileHandler(GlbFileChecker(), MainScope())
        val session =
            ArSessionHandler(::ArSessionModel, CoroutineScope(Dispatchers.Main.immediate)) { eventSink?.success(it) }
        arSession = session
        arEditor =
            ArEditorHandler(session.session, CoroutineScope(Dispatchers.Main.immediate)) { eventSink?.success(it) }
        methodChannel =
            MethodChannel(binding.binaryMessenger, METHOD_CHANNEL).also {
                it.setMethodCallHandler(this)
            }
        eventChannel =
            EventChannel(binding.binaryMessenger, EVENT_CHANNEL).also {
                it.setStreamHandler(this)
            }
        scanEventChannel =
            EventChannel(binding.binaryMessenger, SCAN_EVENT_CHANNEL).also {
                it.setStreamHandler(roomScan)
            }
        binding.platformViewRegistry.registerViewFactory(AR_VIEW_TYPE, ArViewFactory(session, roomScan) { activity })
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        methodChannel?.setMethodCallHandler(null)
        eventChannel?.setStreamHandler(null)
        scanEventChannel?.setStreamHandler(null)
        capabilityProfile?.cancel()
        arServices?.cancel()
        modelFiles?.cancel()
        arEditor?.cancel()
        arSession?.close()
        roomScan.close()
        capabilityProfile = null
        arServices = null
        modelFiles = null
        arSession = null
        arEditor = null
        methodChannel = null
        eventChannel = null
        scanEventChannel = null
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
        if (roomScan.handle(call.method, call.arguments, result)) return
        when (call.method) {
            "getCapabilityProfile" -> capabilityProfile?.handle(result) ?: result.notImplemented()
            "installArServices" -> arServices?.handle(activity, result) ?: result.notImplemented()
            "checkModelFile" -> modelFiles?.handle(call.arguments, result) ?: result.notImplemented()
            in ArEditorHandler.METHODS ->
                arEditor?.handle(call.method, call.arguments, result)
                    ?: result.notImplemented()
            else -> arSession?.handle(call.method, result) ?: result.notImplemented()
        }
    }

    override fun onListen(
        arguments: Any?,
        events: EventChannel.EventSink?,
    ) {
        eventSink = events
    }

    override fun onCancel(arguments: Any?) {
        eventSink = null
    }

    companion object {
        const val METHOD_CHANNEL = "com.roomplannerar.ar_bridge/methods"
        const val EVENT_CHANNEL = "com.roomplannerar.ar_bridge/session_events"
        const val SCAN_EVENT_CHANNEL = "com.roomplannerar.ar_bridge/scan_events"
        const val AR_VIEW_TYPE = "com.roomplannerar.ar_bridge/ar_view"
    }
}
