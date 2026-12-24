package com.roomplannerar.core.ui.format

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

/**
 * [DeviceFormats] that follows changes made while the app runs: region, time zone, 12/24-hour setting.
 * Call it once per screen (it registers a receiver) and pass the result down to list items.
 */
@Composable
fun rememberDeviceFormats(): DeviceFormats {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    var formats by remember(context) { mutableStateOf(context.deviceFormats()) }

    DisposableEffect(context, configuration) {
        formats = context.deviceFormats()
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    receiverContext: Context,
                    intent: Intent,
                ) {
                    formats = context.deviceFormats()
                }
            }
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_TIME_CHANGED) // also sent when the 12/24-hour setting changes
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_LOCALE_CHANGED)
            }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    // A broadcast may be missed or delayed while the app is in the background.
    LifecycleResumeEffect(context) {
        formats = context.deviceFormats()
        onPauseOrDispose {}
    }
    return formats
}
