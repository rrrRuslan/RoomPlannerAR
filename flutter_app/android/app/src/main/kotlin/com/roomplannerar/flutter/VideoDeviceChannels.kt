package com.roomplannerar.flutter

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.view.WindowManager
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel

/**
 * What `video_player` leaves to the app (`core/platform/video_device.dart`):
 * the screen stays on while a video plays, and unplugged headphones are told
 * to Dart, which pauses.
 */
class VideoDeviceChannels(private val activity: Activity) : EventChannel.StreamHandler {
    private var receiver: BroadcastReceiver? = null

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, "com.roomplannerar.flutter/video")
            .setMethodCallHandler { call, result ->
                if (call.method == "keepScreenOn") {
                    val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                    if (call.arguments == true) {
                        activity.window.addFlags(flag)
                    } else {
                        activity.window.clearFlags(flag)
                    }
                    result.success(null)
                } else {
                    result.notImplemented()
                }
            }
        EventChannel(messenger, "com.roomplannerar.flutter/becoming_noisy")
            .setStreamHandler(this)
    }

    override fun onListen(arguments: Any?, events: EventChannel.EventSink) {
        release()
        val next = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                    events.success(null)
                }
            }
        }
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.registerReceiver(next, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            activity.registerReceiver(next, filter)
        }
        receiver = next
    }

    override fun onCancel(arguments: Any?) = release()

    fun release() {
        receiver?.let { activity.unregisterReceiver(it) }
        receiver = null
    }
}
