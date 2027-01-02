package com.roomplannerar.feature.arsession.editor

import com.roomplannerar.core.ar.placement.ArModel
import com.roomplannerar.core.ar.placement.ArPlacementEvent
import com.roomplannerar.core.ar.placement.ArPlacementMode
import com.roomplannerar.core.ar.placement.PlacementSurface
import com.roomplannerar.core.ar.placement.ReticleState
import com.roomplannerar.core.ar.session.ArSession
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.ar.session.ArTracking
import com.roomplannerar.core.data.catalog.CatalogDiagnostics
import com.roomplannerar.core.data.catalog.ReadyModel
import com.roomplannerar.core.data.catalog.Surface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A file that is read faster than this shows no message. */
private const val SLOW_LOADING_MILLIS = 300L

/** The reticle is read out no more often than this. */
private const val RETICLE_MILLIS = 2_000L

/**
 * The state of the editor over the placement of [session]; a part of the ViewModel of the AR screen, so it lives as
 * long as the session does. Nothing is saved: after process death there is no design to come back to.
 *
 * Call everything on the main thread.
 */
@Suppress("TooManyFunctions") // one small step per action and per thing that happens
class ArEditor(
    session: ArSession,
    private val scope: CoroutineScope,
    private val diagnostics: CatalogDiagnostics,
    private val tips: EditorTipsStore,
) {
    private val placement = session.placement
    private val _uiState = MutableStateFlow(ArEditorUiState())
    val uiState: StateFlow<ArEditorUiState> = _uiState.asStateFlow()

    /** The models that came from the catalog, by id: `core:ar` knows only their files. */
    private val chosen = mutableMapOf<String, ReadyModel>()
    private var mode: ArPlacementMode = ArPlacementMode.Idle
    private var slowLoading: Job? = null
    private var notices = 0

    private var lost = false

    /** Null until the marks are read: no tips before that. */
    private var tipsDone: Set<EditorTipSet>? = null

    /** The set and the state of the panel that the current tip belongs to. */
    private var tipPlace: Pair<EditorTipSet?, Any>? = null
    private var tipStep = 0
    private var tipHidden = false

    init {
        // Events are not kept for a late collector, so it starts before anything can be sent.
        scope.launch(start = CoroutineStart.UNDISPATCHED) { placement.events.collect(::onEvent) }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            placement.state
                .map { it.mode }
                .distinctUntilChanged()
                .collect(::onMode)
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) { announceReticle() }
        scope.launch(start = CoroutineStart.UNDISPATCHED) { session.state.collect(::onSession) }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            tipsDone = tips.done()
            // The tip follows everything else in the state.
            _uiState.collect { refreshTip() }
        }
    }

    /** A model that the catalog hands over. */
    fun insert(ready: ReadyModel) {
        val model = ready.model
        chosen[model.id] = ready
        _uiState.update { it.copy(notice = null) }
        placement.add(ArModel(model.id, ready.file, model.placement.surface.inAr()))
    }

    fun onAction(action: ArEditorAction) {
        // A tip goes away when a button of the panel is pressed.
        if (action in panelActions) {
            tipHidden = true
            refreshTip()
        }
        when (action) {
            ArEditorAction.Cancel -> cancel()
            ArEditorAction.AddItem -> openCatalog()
            ArEditorAction.Remove -> placement.cancel()
            ArEditorAction.Confirm -> confirm()
            ArEditorAction.Done -> placement.done()
            ArEditorAction.Delete -> placement.delete()
            ArEditorAction.Back -> back()
            ArEditorAction.DismissDialog -> _uiState.update { it.copy(discardDialog = false) }
            ArEditorAction.Discard -> _uiState.update { it.copy(discardDialog = false, leave = true) }
            ArEditorAction.CatalogClosed -> _uiState.update { it.copy(catalogOpen = false) }
            ArEditorAction.NextTip -> nextTip()
            is ArEditorAction.NoticeShown -> _uiState.update { it.withoutNotice(action.id) }
        }
    }

    private fun nextTip() {
        val tip = _uiState.value.tip ?: return
        if (tip.isLast) {
            tipsDone = tipsDone.orEmpty() + tip.set
            scope.launch { tips.complete(tip.set) }
        } else {
            tipStep++
        }
        refreshTip()
    }

    /** An unfinished set starts from its first tip whenever the editor comes to its state again. */
    private fun refreshTip() {
        val done = tipsDone ?: return
        val state = _uiState.value
        val set =
            when {
                lost || state.discardDialog || state.catalogOpen || state.leave -> null
                state.panel != EditorPanel.Idle -> EditorTipSet.EDITING
                state.addEnabled -> EditorTipSet.BASICS
                else -> null
            }
        val place = set to state.panel::class
        if (place != tipPlace) {
            tipPlace = place
            tipStep = 0
            tipHidden = false
        }
        val tip = set?.takeUnless { tipHidden || it in done }?.let { EditorTip(it, tipStep) }
        _uiState.update { it.copy(tip = tip) }
    }

    private fun ArEditorUiState.withoutNotice(id: Int) = if (notice?.id == id) copy(notice = null) else this

    /** A new design has changes only when it has placed models. */
    private fun cancel() {
        val changed =
            placement.state.value.items
                .isNotEmpty()
        _uiState.update { if (changed) it.copy(discardDialog = true) else it.copy(leave = true) }
    }

    private fun back() {
        when (placement.state.value.mode) {
            is ArPlacementMode.Pending -> placement.cancel()
            is ArPlacementMode.Selected -> placement.done()
            ArPlacementMode.Idle, is ArPlacementMode.Loading -> cancel()
        }
    }

    private fun openCatalog() {
        if (placement.state.value.mode != ArPlacementMode.Idle) return
        _uiState.update { it.copy(catalogOpen = true, notice = null, announcement = null) }
    }

    private fun confirm() {
        val pending = placement.state.value.mode as? ArPlacementMode.Pending ?: return
        if (!placement.confirm()) show(EditorMessage.NeedsSurface(pending.model.surface))
    }

    private fun show(message: EditorMessage) {
        notices++
        _uiState.update { it.copy(notice = EditorNotice(notices, message)) }
    }

    private fun announce(announcement: EditorAnnouncement) = _uiState.update { it.copy(announcement = announcement) }

    private fun nameOf(model: ArModel) = chosen[model.id]?.model?.name.orEmpty()

    private fun onMode(new: ArPlacementMode) {
        val old = mode
        mode = new
        _uiState.update {
            it.copy(
                panel = new.panel(),
                addEnabled = new !is ArPlacementMode.Loading,
                adding = it.adding && new is ArPlacementMode.Loading,
                // The hint about a surface belongs to the model at the reticle.
                notice =
                    it.notice?.takeUnless { notice ->
                        notice.message is EditorMessage.NeedsSurface && new !is ArPlacementMode.Pending
                    },
            )
        }
        if (new is ArPlacementMode.Loading) {
            slowLoading =
                scope.launch {
                    delay(SLOW_LOADING_MILLIS)
                    _uiState.update { it.copy(adding = true) }
                }
        } else {
            slowLoading?.cancel()
        }
        announceModeChange(old, new)
    }

    private fun announceModeChange(
        old: ArPlacementMode,
        new: ArPlacementMode,
    ) {
        val items = placement.state.value.items
        if (new is ArPlacementMode.Pending && old !is ArPlacementMode.Pending) {
            announce(EditorAnnouncement.Pending(nameOf(new.model)))
        } else if (new is ArPlacementMode.Selected) {
            val item = items.firstOrNull { it.id == new.itemId } ?: return
            announce(EditorAnnouncement.Selected(nameOf(item.model)))
        } else if (old is ArPlacementMode.Selected && items.any { it.id == old.itemId }) {
            // A deleted model is told about by its event.
            announce(EditorAnnouncement.SelectionCleared)
        }
    }

    private fun onEvent(event: ArPlacementEvent) {
        when (event) {
            is ArPlacementEvent.Placed -> {
                announce(EditorAnnouncement.Placed(nameOf(event.item.model)))
            }

            is ArPlacementEvent.Cancelled -> {
                announce(EditorAnnouncement.Removed(nameOf(event.model)))
            }

            is ArPlacementEvent.Deleted -> {
                announce(EditorAnnouncement.Removed(nameOf(event.item.model)))
            }

            // Nothing to show or to read out: they are for analytics.
            is ArPlacementEvent.Moved, is ArPlacementEvent.Rotated -> {}

            is ArPlacementEvent.LoadFailed -> {
                // The id, the version and the type only: no paths and no URLs.
                diagnostics.log(
                    "model_show_failed model_id=${event.model.id} " +
                        "version=${chosen[event.model.id]?.version ?: "-"} error=${event.error.name.lowercase()}",
                )
                show(EditorMessage.AddFailed)
            }
        }
    }

    /** Only a change of what "Confirm" can do; the latest one, when changes come faster than they can be read. */
    private suspend fun announceReticle() {
        var fits = false
        placement.state
            .map { it.mode as? ArPlacementMode.Pending }
            .mapNotNull { pending ->
                when (pending?.reticle) {
                    null -> Aim(null, fits = false)

                    ReticleState.READY -> Aim(pending.model.surface, fits = true)

                    ReticleState.UNSUITABLE -> Aim(pending.model.surface, fits = false)

                    // Not yet long enough to say anything.
                    ReticleState.SUITABLE -> null
                }
            }.distinctUntilChanged()
            .conflate()
            .collect { aim ->
                val changed = aim.fits != fits
                fits = aim.fits
                if (aim.surface != null && changed) {
                    announce(if (aim.fits) EditorAnnouncement.Fits else EditorAnnouncement.DoesNotFit(aim.surface))
                    delay(RETICLE_MILLIS)
                }
            }
    }

    private class Aim(
        /** Null: there is no reticle. */
        val surface: PlacementSurface?,
        val fits: Boolean,
    ) {
        override fun equals(other: Any?) = other is Aim && other.surface == surface && other.fits == fits

        override fun hashCode() = 31 * surface.hashCode() + fits.hashCode()
    }

    private fun onSession(state: ArSessionState) {
        lost = (state as? ArSessionState.Running)?.tracking != ArTracking.NORMAL
        // What was said before must not be read again when the editor comes back.
        if (lost) _uiState.update { it.copy(announcement = null) }
        refreshTip()
        // A failed session has its own screen; "Retry" empties the scene.
        if (state is ArSessionState.Failed) _uiState.update { it.copy(discardDialog = false, notice = null) }
    }
}

private val panelActions =
    setOf(
        ArEditorAction.Cancel,
        ArEditorAction.AddItem,
        ArEditorAction.Remove,
        ArEditorAction.Confirm,
        ArEditorAction.Done,
        ArEditorAction.Delete,
    )

private fun ArPlacementMode.panel(): EditorPanel =
    when (this) {
        ArPlacementMode.Idle, is ArPlacementMode.Loading -> EditorPanel.Idle
        is ArPlacementMode.Pending -> EditorPanel.Pending(confirmReady = reticle == ReticleState.READY)
        is ArPlacementMode.Selected -> EditorPanel.Selected
    }

private fun Surface.inAr() =
    when (this) {
        Surface.Floor -> PlacementSurface.FLOOR
        Surface.Wall -> PlacementSurface.WALL
        Surface.Ceiling -> PlacementSurface.CEILING
    }
