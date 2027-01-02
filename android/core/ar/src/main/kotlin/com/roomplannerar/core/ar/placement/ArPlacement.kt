package com.roomplannerar.core.ar.placement

import com.roomplannerar.core.ar.setup.Vector3
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * The models of a design in AR (`ar-placement`), a part of `ArSession`; in tests use `FakeArPlacement`.
 *
 * Works from "Ready for placement". The user moves, turns and selects the models on `ArSessionView`, everything else
 * is a command here. Call everything on the main thread. Commands that do not fit the current mode do nothing.
 *
 * Limited tracking and the background change nothing here, the view hides the models meanwhile. `ArSession.retry` and
 * a recreated activity remove them all.
 */
interface ArPlacement {
    val state: StateFlow<ArPlacementState>

    /** What has just happened, once each. Nothing is kept for a late collector: collect from the start. */
    val events: SharedFlow<ArPlacementEvent>

    /** From [ArPlacementMode.Idle]: shows [model] at the reticle as soon as its file is loaded. */
    fun add(model: ArModel)

    /**
     * Places the pending model at the reticle. False when it cannot be placed there: tell the user to point the camera
     * at a surface of the type [ArModel.surface].
     */
    fun confirm(): Boolean

    /** Removes the model that is loading or pending. */
    fun cancel()

    /** "Done": nothing is selected any more. */
    fun done()

    /** Deletes the selected model. */
    fun delete()
}

/** [items] are the placed models, the oldest first; a pending model is not one of them. */
data class ArPlacementState(
    val mode: ArPlacementMode = ArPlacementMode.Idle,
    val items: List<ArItem> = emptyList(),
)

sealed interface ArPlacementMode {
    /** Nothing is pending or selected; the only mode where the user can move, turn and select models. */
    data object Idle : ArPlacementMode

    /** The file is being loaded, nothing new is in the scene yet. Then [Pending], or [Idle] when it fails. */
    data class Loading(
        val model: ArModel,
    ) : ArPlacementMode

    /** The model is translucent at the reticle and waits for [ArPlacement.confirm] or [ArPlacement.cancel]. */
    data class Pending(
        val model: ArModel,
        val reticle: ReticleState,
    ) : ArPlacementMode

    /** The model is highlighted and waits for [ArPlacement.done] or [ArPlacement.delete]. */
    data class Selected(
        val itemId: Int,
    ) : ArPlacementMode
}

enum class ReticleState {
    /** No surface, a surface of another type, or one smaller than 40 x 40 cm. */
    UNSUITABLE,

    /** The surface fits, but the reticle has been on it for less than 0.8 s. */
    SUITABLE,

    /** [ArPlacement.confirm] works. */
    READY,
}

sealed interface ArPlacementEvent {
    data class Placed(
        val item: ArItem,
    ) : ArPlacementEvent

    data class Cancelled(
        val model: ArModel,
    ) : ArPlacementEvent

    /** Once, when the finger is lifted, and only when the item stands in another place. */
    data class Moved(
        val item: ArItem,
    ) : ArPlacementEvent

    /** Once, when the fingers are lifted, and only when the item has turned. */
    data class Rotated(
        val item: ArItem,
    ) : ArPlacementEvent

    data class Deleted(
        val item: ArItem,
    ) : ArPlacementEvent

    /** The model cannot be shown; the placed ones have not changed. */
    data class LoadFailed(
        val model: ArModel,
        val error: ArModelError,
    ) : ArPlacementEvent
}

enum class ArModelError {
    /** The file is missing or cannot be read. */
    FILE_NOT_READ,

    /** The file is not a model that the app can show, or there is not enough memory for it. */
    NOT_SHOWN,
}

/**
 * A model to place. [file] is a GLB on the device that has passed `ModelFileChecker`, by the conventions of
 * `ModelFiles` in contracts/openapi.yaml. [id] is only for the caller: it comes back in the state and the events.
 */
data class ArModel(
    val id: String,
    val file: File,
    val surface: PlacementSurface,
)

/** Where a model may stand: `Placement.surface` of the catalog. */
enum class PlacementSurface {
    /** Any horizontal surface that faces up: the floor, a real table. */
    FLOOR,
    WALL,
    CEILING,
}

/**
 * A placed model; [id] is unique in the session. [pose] is from the last placing, move or turn, so the design has
 * changed when the items differ.
 */
data class ArItem(
    val id: Int,
    val model: ArModel,
    val pose: ItemPose,
)

/**
 * World coordinates of the AR session, in meters. [position] is the pivot of the model file. [yawDegrees] is the turn
 * around the vertical axis, counterclockwise from above; at 0 the front looks to +Z. A model never tilts.
 */
data class ItemPose(
    val position: Vector3,
    val yawDegrees: Double,
)
