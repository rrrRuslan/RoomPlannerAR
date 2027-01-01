package com.roomplannerar.feature.arsession.editor

import com.roomplannerar.core.ar.placement.PlacementSurface

/** The editor over the camera from "Ready for placement" (`docs/design/screens/ar-editor.md`). */
data class ArEditorUiState(
    val panel: EditorPanel = EditorPanel.Idle,
    /** False while the file of the chosen model is being read. */
    val addEnabled: Boolean = true,
    /** The file takes long enough to be read that "Adding item…" is shown. */
    val adding: Boolean = false,
    /** A message for a few seconds, in place of the permanent one. */
    val notice: EditorNotice? = null,
    val discardDialog: Boolean = false,
    val tip: EditorTip? = null,
    /** The catalog lies over the editor. */
    val catalogOpen: Boolean = false,
    /** What the screen reader is told; nothing on the screen shows it. */
    val announcement: EditorAnnouncement? = null,
    /** The user has left the editor: the screen has to be closed. */
    val leave: Boolean = false,
)

/** The three states of the panel. */
sealed interface EditorPanel {
    /** Nothing is pending or selected. */
    data object Idle : EditorPanel

    /** A model is at the reticle. */
    data class Pending(
        val confirmReady: Boolean,
    ) : EditorPanel

    data object Selected : EditorPanel
}

/** A new [id] starts the time of the message anew. */
data class EditorNotice(
    val id: Int,
    val message: EditorMessage,
)

sealed interface EditorMessage {
    /** "Confirm" was pressed on a surface where the model cannot stand. */
    data class NeedsSurface(
        val surface: PlacementSurface,
    ) : EditorMessage

    data object AddFailed : EditorMessage
}

sealed interface EditorAnnouncement {
    data class Pending(
        val name: String,
    ) : EditorAnnouncement

    data object Fits : EditorAnnouncement

    data class DoesNotFit(
        val surface: PlacementSurface,
    ) : EditorAnnouncement

    data class Placed(
        val name: String,
    ) : EditorAnnouncement

    data class Selected(
        val name: String,
    ) : EditorAnnouncement

    data object SelectionCleared : EditorAnnouncement

    data class Removed(
        val name: String,
    ) : EditorAnnouncement
}

sealed interface ArEditorAction {
    data object Cancel : ArEditorAction

    data object AddItem : ArEditorAction

    /** The pending model. */
    data object Remove : ArEditorAction

    data object Confirm : ArEditorAction

    data object Done : ArEditorAction

    /** The selected model. */
    data object Delete : ArEditorAction

    /** The system "Back" with tracking that works; it does what the state of the panel says. */
    data object Back : ArEditorAction

    data object DismissDialog : ArEditorAction

    data object Discard : ArEditorAction

    data object CatalogClosed : ArEditorAction

    /** "Next", and "Start" on the last tip of a set. */
    data object NextTip : ArEditorAction

    data class NoticeShown(
        val id: Int,
    ) : ArEditorAction
}
