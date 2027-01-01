package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.model.RoomModel
import com.roomplannerar.core.ar.session.ArSessionError
import kotlinx.coroutines.flow.StateFlow

/** Opens a guided room scan; inject it into the ViewModel of the scan screen. */
fun interface RoomScanFactory {
    /**
     * Check the capability profile and the camera permission first, as for `ArSessionFactory`. [units] are those of
     * the device region: sizes are rounded to them, but always given in meters.
     */
    fun open(units: LengthUnits): RoomScan
}

enum class LengthUnits {
    /** To 1 cm. */
    METRIC,

    /** To 1 inch. */
    IMPERIAL,
}

/**
 * The guided scan of a room by its corners (`room-scan`), without ARCore types; in tests use `FakeRoomScan`.
 *
 * Keep it in the ViewModel and show its camera with `RoomScanView`. The user aims with the centre of the screen and
 * marks points with [mark]. Call everything on the main thread. Commands that do not fit the current state or step do
 * nothing. All lengths are in meters.
 */
@Suppress("TooManyFunctions") // The commands of one screen.
interface RoomScan {
    /** Starts as [RoomScanState.Starting]. */
    val state: StateFlow<RoomScanState>

    /** Start on the tips. */
    fun start()

    /** "+": a corner of the room or of an opening at the reticle. Returns why it was not marked, or null. */
    fun mark(): MarkProblem?

    /**
     * Opens the closed outline or removes the last corner; while an opening is marked, removes its first corner.
     * Openings on the removed walls go too: returns how many.
     */
    fun undo(): Int

    /** After every change of the field; null when it is empty or not a number. */
    fun setWallHeight(meters: Double?)

    /** From [ScanStep.Outline] to [ScanStep.MarkingOpening]. */
    fun addOpening(type: OpeningType)

    /** From [ScanStep.Outline] to [ScanStep.EditingOpening]. */
    fun editOpening(id: String)

    /**
     * Saves the opening of [ScanStep.EditingOpening] with the sizes from the sheet. [sillHeightMeters] is only for a
     * window: doors and passages start at the floor. Returns why it was not saved, then the sheet stays, or null.
     */
    fun saveOpening(
        widthMeters: Double,
        heightMeters: Double,
        sillHeightMeters: Double = 0.0,
    ): OpeningProblem?

    /** Leaves the marking or the sheet; a new opening is dropped, a saved one stays as it was. */
    fun cancelOpening()

    fun deleteOpening(id: String)

    /** Works when [RoomScanState.Scanning.canFinish], then [RoomScanState.Finished]. */
    fun finish()

    /** After an interruption or the end: an empty scan at once, without the tips. */
    fun restart()

    /** After [RoomScanState.Failed]. */
    fun retry()

    /**
     * On every exit from the screen; the scan cannot be used again. Call it before the navigation, not only in
     * `onCleared`: otherwise the leaving screen shows an interruption. Safe to call twice.
     */
    fun close()
}

sealed interface RoomScanState {
    /** Until the camera gives its first image. */
    data object Starting : RoomScanState

    /** The camera or AR did not start: [RoomScan.retry]. */
    data class Failed(
        val error: ArSessionError,
    ) : RoomScanState

    /** The camera works, the scan waits for [RoomScan.start]. */
    data object Tips : RoomScanState

    data class Scanning(
        val step: ScanStep = ScanStep.Corners(CornerReticle.NO_FLOOR),
        val hint: ScanHint = ScanHint.NONE,
        /** Ask before the exit when it is not 0. */
        val cornerCount: Int = 0,
        /** In the order of the corners; the last one closes the outline once it is closed. */
        val wallLengthsMeters: List<Double> = emptyList(),
        val wallHeight: WallHeight = WallHeight(LengthUnits.METRIC.defaultHeight),
        val openings: List<ScanOpening> = emptyList(),
    ) : RoomScanState {
        val canFinish: Boolean get() = step == ScanStep.Outline && wallHeight.problem == null
    }

    /** The background, a call or a lost tracking: the corners are gone. [RoomScan.restart]. */
    data object Interrupted : RoomScanState

    /** Take `RoomScanView` away. The result survives the background. */
    data class Finished(
        val model: RoomModel,
    ) : RoomScanState

    /** [RoomScan.finish] could not make a room model: [RoomScan.restart]. */
    data object ProcessingFailed : RoomScanState
}

sealed interface ScanStep {
    /** The user marks the corners where the walls meet the floor. */
    data class Corners(
        val reticle: CornerReticle,
    ) : ScanStep

    /** The outline is closed: the height, the openings and Finish. The camera is not needed. */
    data object Outline : ScanStep

    /** The user marks two opposite corners of an opening on a wall of the plan. */
    data class MarkingOpening(
        val type: OpeningType,
        val isFirstCornerMarked: Boolean = false,
        /** Whether [RoomScan.mark] can work now. */
        val isOnWall: Boolean = false,
    ) : ScanStep

    /** The sheet with the sizes: a new opening with the measured ones or a saved opening. */
    data class EditingOpening(
        val opening: ScanOpening,
        val isNew: Boolean,
    ) : ScanStep
}

enum class CornerReticle {
    /** The floor is not found yet, or the tracking is limited. */
    NO_FLOOR,

    /** The floor is known, but the user aims above it or too far. */
    OFF_FLOOR,
    READY,

    /** At the first corner: [RoomScan.mark] closes the outline. */
    CLOSES_OUTLINE,
}

/** Visible for a second at least. Only while the user aims. */
enum class ScanHint {
    NONE,
    LOW_LIGHT,
    FAST_MOTION,
    FEW_DETAILS,
    TOO_CLOSE,

    /** The tracking starts or finds the place again. */
    MOVE_SLOWLY,
}

/** One for all walls. [meters] is null when the field has no number; it is rounded to the units. */
data class WallHeight(
    val meters: Double?,
    val problem: HeightProblem? = null,
)

enum class HeightProblem {
    /** Not in 1.50-6.00 m or 59-236 in. */
    OUT_OF_RANGE,

    /** An opening is higher. */
    LOWER_THAN_OPENING,
}

data class ScanOpening(
    val id: String,
    /** In [RoomScanState.Scanning.wallLengthsMeters]. */
    val wallIndex: Int,
    val type: OpeningType,
    /** From the start of the wall to the middle of the opening. */
    val offsetMeters: Double,
    val widthMeters: Double,
    val heightMeters: Double,
    val sillHeightMeters: Double = 0.0,
)

enum class MarkProblem {
    /** Move the phone slowly over the floor. */
    FLOOR_NOT_FOUND,

    /** The user aims above the floor or too far. */
    NOT_ON_FLOOR,

    /** [RoomScanState.Scanning.hint] tells what to do. */
    TRACKING_LIMITED,

    /** The outline cannot be closed with two corners. */
    TOO_FEW_CORNERS,
    WALLS_CROSS,
    WALL_TOO_SHORT,

    /** The user does not aim at a wall of the plan. */
    NOT_ON_WALL,

    /** The second corner of an opening is almost at the first one. */
    OPENING_TOO_SMALL,
}

enum class OpeningProblem {
    /** A size is not a positive number. */
    WRONG_SIZE,
    DOES_NOT_FIT_WALL,
    TALLER_THAN_WALLS,
    OVERLAPS,
}
