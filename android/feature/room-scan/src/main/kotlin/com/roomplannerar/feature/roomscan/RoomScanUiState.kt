package com.roomplannerar.feature.roomscan

import androidx.compose.runtime.Immutable
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.model.RoomModel
import com.roomplannerar.core.ar.scan.OpeningProblem
import com.roomplannerar.core.ar.scan.RoomScanState

/** The scan screen (room-scan.md). */
@Immutable
sealed interface RoomScanUiState {
    data object Starting : RoomScanUiState

    data object StartFailed : RoomScanUiState

    data object Tips : RoomScanUiState

    data class Scanning(
        val scan: RoomScanState.Scanning,
        val height: LengthInput,
        /** Replaces the message of the step for some seconds. */
        val notice: ScanNotice? = null,
        /** The sheet with the sizes of an opening. */
        val opening: OpeningInput? = null,
        /** The sheet with the types of openings. */
        val isChoosingOpening: Boolean = false,
        val isDiscardAsked: Boolean = false,
    ) : RoomScanUiState

    data object Interrupted : RoomScanUiState

    data object Processing : RoomScanUiState

    data object ProcessingFailed : RoomScanUiState

    data class Preview(
        val model: RoomModel,
        val isDiscardAsked: Boolean = false,
        /** The dialog with the name. */
        val naming: Naming? = null,
    ) : RoomScanUiState
}

/** [id] tells apart the same notices that come one after another. */
data class ScanNotice(
    val kind: Kind,
    val id: Int = 0,
) {
    enum class Kind {
        FIND_FLOOR,
        AIM_AT_FLOOR,
        THREE_CORNERS_NEEDED,
        WALLS_CROSS_OR_SHORT,
        NOT_ON_WALL,
        OPENING_TOO_SMALL,
        OPENINGS_REMOVED,
    }
}

data class OpeningInput(
    val type: OpeningType,
    /** A saved opening can be deleted. */
    val isNew: Boolean,
    val width: LengthInput,
    val height: LengthInput,
    /** Only for a window. */
    val sill: LengthInput? = null,
    val problem: OpeningProblem? = null,
)

data class Naming(
    val name: String = "",
    val isSaving: Boolean = false,
    val error: NameError? = null,
)

enum class NameError {
    WRONG_LENGTH,
    NOT_ENOUGH_STORAGE,
    SAVE_FAILED,
}

/** What the user does. */
sealed interface RoomScanAction {
    /**
     * The system "Back" and the buttons that do the same: "Close", "Cancel", "Keep scanning". It closes what is on
     * top: a dialog, a sheet, the marking of an opening, then the screen, which may ask first.
     */
    data object Back : RoomScanAction

    /** In the dialog of an exit. */
    data object Discard : RoomScanAction

    data object Retry : RoomScanAction

    data object Restart : RoomScanAction

    /** While the room is being scanned. */
    sealed interface Scanning : RoomScanAction

    data object Start : Scanning

    data object Mark : Scanning

    data object Undo : Scanning

    data class NoticeShown(
        val notice: ScanNotice,
    ) : Scanning

    data class ChangeHeight(
        val height: LengthInput,
    ) : Scanning

    data object Finish : Scanning
}

sealed interface OpeningAction : RoomScanAction {
    data object Add : OpeningAction

    data class Choose(
        val type: OpeningType,
    ) : OpeningAction

    data class Edit(
        val id: String,
    ) : OpeningAction

    data class Change(
        val opening: OpeningInput,
    ) : OpeningAction

    data object Save : OpeningAction

    data object Delete : OpeningAction
}

sealed interface NameAction : RoomScanAction {
    /** "Done" in the preview. */
    data object Open : NameAction

    data class Change(
        val name: String,
    ) : NameAction

    data object Save : NameAction
}
