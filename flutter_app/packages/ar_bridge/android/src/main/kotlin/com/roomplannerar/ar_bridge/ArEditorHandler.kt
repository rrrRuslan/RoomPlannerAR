package com.roomplannerar.ar_bridge

import com.roomplannerar.core.ar.placement.ArItem
import com.roomplannerar.core.ar.placement.ArModel
import com.roomplannerar.core.ar.placement.ArModelError
import com.roomplannerar.core.ar.placement.ArPlacement
import com.roomplannerar.core.ar.placement.ArPlacementEvent
import com.roomplannerar.core.ar.placement.ArPlacementMode
import com.roomplannerar.core.ar.placement.ArPlacementState
import com.roomplannerar.core.ar.placement.PlacementSurface
import com.roomplannerar.core.ar.placement.ReticleState
import com.roomplannerar.core.ar.session.ArSession
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File

/**
 * The editor of the open session: answers its methods and sends its changes to Dart with [send]. [scope] has to run
 * at once on the main thread, so that Dart gets every change before the next one.
 */
internal class ArEditorHandler(
    private val session: StateFlow<ArSession?>,
    private val scope: CoroutineScope,
    private val send: (Map<String, Any>) -> Unit,
) {
    init {
        scope.launch { session.collectLatest { it?.let { open -> forward(open.placement) } } }
    }

    /** [method] is one of [METHODS]. What does not fit the state does nothing. */
    fun handle(
        method: String,
        arguments: Any?,
        result: MethodChannel.Result,
    ) {
        val placement = session.value?.placement
        when (method) {
            "confirmPlacement" -> {
                return result.success(placement?.confirm() ?: false)
            }

            "addModel" -> {
                val model = arModel(arguments) ?: return result.error("unknown", "Wrong model", null)
                placement?.add(model)
            }

            "cancelPlacement" -> {
                placement?.cancel()
            }

            "done" -> {
                placement?.done()
            }

            "deleteSelected" -> {
                placement?.delete()
            }
        }
        result.success(null)
    }

    fun cancel() = scope.cancel()

    /** Without the first state: Dart starts with an empty editor too. */
    private suspend fun forward(placement: ArPlacement) =
        coroutineScope {
            launch {
                placement.state
                    .map { it.toWire() }
                    .distinctUntilChanged()
                    .drop(1)
                    .collect { send(mapOf("editor" to it)) }
            }
            launch {
                placement.events.collect { event ->
                    event.toWire()?.let { send(mapOf("editor" to placement.state.value.toWire() + ("event" to it))) }
                }
            }
        }

    companion object {
        val METHODS = setOf("addModel", "confirmPlacement", "cancelPlacement", "done", "deleteSelected")
    }
}

/**
 * `ArModel.toWire` of `lib/src/ar_editor_state.dart`; null when it is not one. `canHoldItems` and `canBePlacedOnItem`
 * are for item on item placement (slice 7b).
 */
internal fun arModel(wire: Any?): ArModel? {
    val values = wire as? Map<*, *>
    val modelId = values?.get("modelId") as? String
    val version = values?.get("version") as? Number
    val path = values?.get("filePath") as? String
    val surface = PlacementSurface.entries.find { it.toWire() == values?.get("surface") }
    if (modelId == null || version == null || path == null || surface == null) return null
    return ArModel(id = "$version $modelId", file = File(path), surface = surface)
}

/** core:ar has one id for the caller, Dart has two values: see [arModel]. */
private val ArModel.modelId get() = id.substringAfter(' ')
private val ArModel.version get() = id.substringBefore(' ').toInt()

/** Parsed by `lib/src/ar_editor_state.dart`; shared examples: `test/fixtures/ar_editor_updates.json`. */
internal fun ArPlacementState.toWire(): Map<String, Any> =
    mapOf("placed" to items.map(ArItem::toWire), "mode" to mode.toWire())

private fun ArItem.toWire(): Map<String, Any> =
    mapOf("itemId" to id.toString(), "modelId" to model.modelId, "version" to model.version)

private fun ArPlacementMode.toWire(): Map<String, Any> =
    when (this) {
        ArPlacementMode.Idle -> {
            mapOf("mode" to "idle")
        }

        is ArPlacementMode.Loading -> {
            mapOf("mode" to "loading", "modelId" to model.modelId)
        }

        is ArPlacementMode.Pending -> {
            mapOf(
                "mode" to "pending",
                "modelId" to model.modelId,
                "surface" to model.surface.toWire(),
                "surfaceFits" to (reticle != ReticleState.UNSUITABLE),
                "canConfirm" to (reticle == ReticleState.READY),
            )
        }

        is ArPlacementMode.Selected -> {
            mapOf("mode" to "selected", "itemId" to itemId.toString())
        }
    }

/** Null when Dart has no such event: it sees a cancelled model in the state. */
internal fun ArPlacementEvent.toWire(): Map<String, Any>? =
    when (this) {
        is ArPlacementEvent.Placed -> {
            mapOf("type" to "placed", "model" to item.toWire())
        }

        is ArPlacementEvent.Moved -> {
            mapOf("type" to "moved", "model" to item.toWire())
        }

        is ArPlacementEvent.Rotated -> {
            mapOf("type" to "rotated", "model" to item.toWire())
        }

        is ArPlacementEvent.Deleted -> {
            mapOf("type" to "deleted", "model" to item.toWire())
        }

        is ArPlacementEvent.LoadFailed -> {
            mapOf(
                "type" to "loadFailed",
                "modelId" to model.modelId,
                "version" to model.version,
                "error" to error.toWire(),
            )
        }

        is ArPlacementEvent.Cancelled -> {
            null
        }
    }

private fun PlacementSurface.toWire() =
    when (this) {
        PlacementSurface.FLOOR -> "floor"
        PlacementSurface.WALL -> "wall"
        PlacementSurface.CEILING -> "ceiling"
    }

private fun ArModelError.toWire() =
    when (this) {
        ArModelError.FILE_NOT_READ -> "fileNotReadable"
        ArModelError.NOT_SHOWN -> "damaged"
    }
