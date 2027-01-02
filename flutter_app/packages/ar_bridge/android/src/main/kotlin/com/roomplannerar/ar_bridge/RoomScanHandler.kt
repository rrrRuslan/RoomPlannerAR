package com.roomplannerar.ar_bridge

import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.scan.LengthUnits
import com.roomplannerar.core.ar.scan.RoomScan
import com.roomplannerar.core.ar.scan.RoomScanFactory
import com.roomplannerar.core.ar.scan.RoomScanState
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The only room scan of the app, by corners: answers the scan methods and sends every state to Dart. [scope] has to
 * run at once on the main thread, so that Dart gets every change before the next one.
 */
internal class RoomScanHandler(
    private val scans: RoomScanFactory,
    private val scope: CoroutineScope,
) : EventChannel.StreamHandler {
    private val _scan = MutableStateFlow<RoomScan?>(null)
    private val _labels = MutableStateFlow(WireScanLabels())

    /** For the AR view. */
    val scan: StateFlow<RoomScan?> = _scan.asStateFlow()
    val labels: StateFlow<WireScanLabels> = _labels.asStateFlow()

    private var events: EventChannel.EventSink? = null
    private var states: Job? = null

    /** False for a method of another part of the plugin. */
    fun handle(
        method: String,
        arguments: Any?,
        result: MethodChannel.Result,
    ): Boolean {
        val values = arguments as? Map<*, *>
        when (method) {
            "openScan" -> {
                open(
                    withTips = values?.get("withTips") != false,
                    units = if (values?.get("units") == "imperial") LengthUnits.IMPERIAL else LengthUnits.METRIC,
                )
            }

            "startScan" -> {
                _scan.value?.start()
            }

            "finishScan" -> {
                _scan.value?.finish()
            }

            "closeScan" -> {
                close()
            }

            "scanSetLabels" -> {
                values?.let { _labels.value = _labels.value.with(it) }
            }

            in GUIDED_METHODS -> {
                result.success(_scan.value?.command(method, arguments))
                return true
            }

            else -> {
                return false
            }
        }
        result.success(null)
        return true
    }

    /** Also Retry and Restart, which go on with the same scan: its camera does not have to be closed and opened. */
    private fun open(
        withTips: Boolean,
        units: LengthUnits,
    ) {
        val current = _scan.value
        when (current?.state?.value) {
            is RoomScanState.Failed -> {
                current.retry()
            }

            is RoomScanState.Finished, RoomScanState.Interrupted, RoomScanState.ProcessingFailed -> {
                if (withTips) openNew(units) else current.restart()
            }

            else -> {
                openNew(units)
            }
        }
    }

    private fun openNew(units: LengthUnits) {
        close()
        val scan = scans.open(units)
        _labels.value = _labels.value.copy(units = units)
        _scan.value = scan
        states = scope.launch { scan.state.collect { events?.success(it.toWire()) } }
    }

    fun close() {
        states?.cancel()
        _scan.value?.close()
        _scan.value = null
    }

    override fun onListen(
        arguments: Any?,
        events: EventChannel.EventSink?,
    ) {
        this.events = events
    }

    override fun onCancel(arguments: Any?) {
        events = null
    }

    private companion object {
        val GUIDED_METHODS =
            setOf(
                "scanMark",
                "scanUndo",
                "scanSetWallHeight",
                "scanAddOpening",
                "scanEditOpening",
                "scanSaveOpening",
                "scanCancelOpening",
                "scanDeleteOpening",
            )
    }
}

/** Returns the answer for Dart; wrong arguments do nothing. */
private fun RoomScan.command(
    method: String,
    arguments: Any?,
): Any? {
    when (method) {
        "scanMark" -> return mark()?.wireName
        "scanUndo" -> return undo()
        "scanSaveOpening" -> return saveOpening(arguments as? Map<*, *>)
        "scanSetWallHeight" -> setWallHeight((arguments as? Number)?.toDouble())
        "scanAddOpening" -> OpeningType.entries.find { it.wireName == arguments }?.let(::addOpening)
        "scanEditOpening" -> (arguments as? String)?.let(::editOpening)
        "scanDeleteOpening" -> (arguments as? String)?.let(::deleteOpening)
        "scanCancelOpening" -> cancelOpening()
    }
    return null
}

private fun RoomScan.saveOpening(sizes: Map<*, *>?): String? {
    // Without a number the answer is "wrongSize", like for any other size that is not one.
    val (width, height, sill) =
        listOf("width", "height", "sillHeight").map { (sizes?.get(it) as? Number)?.toDouble() ?: Double.NaN }
    return saveOpening(width, height, sill)?.wireName
}
