package com.roomplannerar.feature.roomscan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.model.RoomModel
import com.roomplannerar.core.ar.scan.MarkProblem
import com.roomplannerar.core.ar.scan.RoomScan
import com.roomplannerar.core.ar.scan.RoomScanFactory
import com.roomplannerar.core.ar.scan.RoomScanState
import com.roomplannerar.core.ar.scan.ScanOpening
import com.roomplannerar.core.ar.scan.ScanStep
import com.roomplannerar.core.data.connectivity.ConnectionBannerController
import com.roomplannerar.core.data.launch.BusyReason
import com.roomplannerar.core.data.launch.BusyRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Why the screen is over. */
sealed interface ScanExit {
    data object Discarded : ScanExit

    data class Saved(
        val scanId: String,
    ) : ScanExit
}

/**
 * Holds the scan for as long as the screen is in the back stack, so the result and the name survive the background.
 * Nothing of them outlives the process.
 */
@Suppress("TooManyFunctions") // The commands of one screen.
@HiltViewModel
class RoomScanViewModel
    @Inject
    constructor(
        scans: RoomScanFactory,
        private val saver: ScanSaver,
        lengthsReader: DeviceLengthsReader,
        busyRegistry: BusyRegistry,
        private val banners: ConnectionBannerController,
        savedState: SavedStateHandle,
    ) : ViewModel() {
        /** What the screen keeps over the state of the scan. */
        private data class Forms(
            val height: LengthInput? = null,
            val notice: ScanNotice? = null,
            val opening: OpeningInput? = null,
            val isChoosingOpening: Boolean = false,
            val isDiscardAsked: Boolean = false,
            val isProcessing: Boolean = false,
            val naming: Naming? = null,
        )

        /** True when the system ended the process and navigation brought the screen back: it has to be left. */
        val isRestored: Boolean = savedState.contains(OPENED)

        private val lengths = lengthsReader.read()

        /** For the camera view; the commands of the screen go through [onAction]. */
        val scan: RoomScan = scans.open(lengths.units)

        /** A forced update must not cover the scan and its unsaved result. */
        private val busy = busyRegistry.acquire(BusyReason.ArSession)

        private var forms = Forms()
        private var notices = 0

        private val _uiState = MutableStateFlow(uiState())
        val uiState: StateFlow<RoomScanUiState> = _uiState.asStateFlow()

        /** Not null once: the scan is closed and the screen has to be left. */
        private val _exit = MutableStateFlow<ScanExit?>(null)
        val exit: StateFlow<ScanExit?> = _exit.asStateFlow()

        init {
            savedState[OPENED] = true
            // The scan works without the network (room-scan.md, 8).
            banners.setSuppressed(true)
            if (isRestored) leave(ScanExit.Discarded)
            viewModelScope.launch { scan.state.collect(::onScan) }
        }

        fun onAction(action: RoomScanAction) {
            if (_exit.value != null) return
            when (action) {
                is OpeningAction -> onOpening(action)
                is NameAction -> onName(action)
                is RoomScanAction.Scanning -> onScanning(action)
                RoomScanAction.Back -> back()
                RoomScanAction.Discard -> if (forms.isDiscardAsked) leave(ScanExit.Discarded)
                RoomScanAction.Retry -> scan.retry()
                RoomScanAction.Restart -> restart()
            }
            publish()
        }

        private fun onScan(state: RoomScanState) {
            val scanning = state as? RoomScanState.Scanning
            forms =
                when {
                    state is RoomScanState.Finished || state is RoomScanState.ProcessingFailed -> forms

                    // The scan is over or not started: its dialogs and sheets close.
                    scanning == null -> Forms()

                    scanning.step is ScanStep.EditingOpening -> forms

                    else -> forms.copy(opening = null)
                }
            publish()
        }

        private fun publish() {
            _uiState.value = uiState()
        }

        private fun uiState(): RoomScanUiState =
            when (val state = scan.state.value) {
                RoomScanState.Starting -> RoomScanUiState.Starting
                is RoomScanState.Failed -> RoomScanUiState.StartFailed
                RoomScanState.Tips -> RoomScanUiState.Tips
                is RoomScanState.Scanning -> scanning(state)
                RoomScanState.Interrupted -> RoomScanUiState.Interrupted
                is RoomScanState.Finished -> processed(preview(state))
                RoomScanState.ProcessingFailed -> processed(RoomScanUiState.ProcessingFailed)
            }

        private fun processed(result: RoomScanUiState) =
            if (forms.isProcessing) RoomScanUiState.Processing else result

        private fun preview(state: RoomScanState.Finished) =
            RoomScanUiState.Preview(state.model, forms.isDiscardAsked, forms.naming)

        private fun scanning(state: RoomScanState.Scanning) =
            RoomScanUiState.Scanning(
                scan = state,
                height = forms.height ?: input(state.wallHeight.meters ?: 0.0),
                notice = forms.notice,
                opening =
                    (state.step as? ScanStep.EditingOpening)?.let { forms.opening ?: it.opening.toInput(it.isNew) },
                isChoosingOpening = forms.isChoosingOpening,
                isDiscardAsked = forms.isDiscardAsked,
            )

        private fun input(meters: Double) = LengthInput.of(meters, lengths.units, lengths.formats)

        private fun ScanOpening.toInput(isNew: Boolean) =
            OpeningInput(
                type = type,
                isNew = isNew,
                width = input(widthMeters),
                height = input(heightMeters),
                sill = if (type == OpeningType.WINDOW) input(sillHeightMeters) else null,
            )

        // The exit.

        private fun back() {
            val state = uiState()
            val step = (state as? RoomScanUiState.Scanning)?.scan?.step
            when {
                state == RoomScanUiState.Processing || forms.naming?.isSaving == true -> {}

                forms.isDiscardAsked || forms.naming != null || forms.isChoosingOpening -> {
                    forms = forms.copy(isDiscardAsked = false, naming = null, isChoosingOpening = false)
                }

                step is ScanStep.MarkingOpening || step is ScanStep.EditingOpening -> {
                    notify(null)
                    scan.cancelOpening()
                }

                state is RoomScanUiState.Preview || (state as? RoomScanUiState.Scanning)?.hasCorners() == true -> {
                    forms = forms.copy(isDiscardAsked = true)
                }

                else -> {
                    leave(ScanExit.Discarded)
                }
            }
        }

        private fun RoomScanUiState.Scanning.hasCorners() = scan.cornerCount > 0

        private fun leave(reason: ScanExit) {
            // Before the navigation: otherwise the leaving screen shows an interruption.
            scan.close()
            _exit.value = reason
        }

        // The scan.

        private fun onScanning(action: RoomScanAction.Scanning) {
            when (action) {
                RoomScanAction.Start -> scan.start()
                RoomScanAction.Mark -> notify(scan.mark()?.notice())
                RoomScanAction.Undo -> undo()
                is RoomScanAction.NoticeShown -> if (forms.notice == action.notice) notify(null)
                is RoomScanAction.ChangeHeight -> changeHeight(action.height)
                RoomScanAction.Finish -> finish()
            }
        }

        private fun restart() {
            forms = Forms()
            scan.restart()
        }

        private fun notify(kind: ScanNotice.Kind?) {
            forms = forms.copy(notice = kind?.let { ScanNotice(it, ++notices) })
        }

        private fun undo() {
            val removed = scan.undo()
            notify(ScanNotice.Kind.OPENINGS_REMOVED.takeIf { removed > 0 })
        }

        private fun changeHeight(height: LengthInput) {
            forms = forms.copy(height = height)
            scan.setWallHeight(height.meters())
        }

        private fun finish() {
            if ((scan.state.value as? RoomScanState.Scanning)?.canFinish != true) return
            forms = Forms(isProcessing = true)
            scan.finish()
            viewModelScope.launch {
                // The result is ready at once: this is the time to read the message.
                delay(PROCESSING_MILLIS)
                forms = forms.copy(isProcessing = false)
                publish()
            }
        }

        // The openings.

        private fun onOpening(action: OpeningAction) {
            when (action) {
                OpeningAction.Add -> {
                    forms = forms.copy(isChoosingOpening = true)
                }

                is OpeningAction.Choose -> {
                    forms = forms.copy(isChoosingOpening = false, notice = null)
                    scan.addOpening(action.type)
                }

                is OpeningAction.Edit -> {
                    scan.editOpening(action.id)
                }

                is OpeningAction.Change -> {
                    forms = forms.copy(opening = action.opening.copy(problem = null))
                }

                OpeningAction.Save -> {
                    saveOpening()
                }

                OpeningAction.Delete -> {
                    editedOpening()?.let { scan.deleteOpening(it.opening.id) }
                }
            }
        }

        private fun editedOpening() =
            (scan.state.value as? RoomScanState.Scanning)?.step as? ScanStep.EditingOpening

        private fun saveOpening() {
            val step = editedOpening() ?: return
            val input = forms.opening ?: step.opening.toInput(step.isNew)
            // An empty field is a wrong size too.
            val problem =
                scan.saveOpening(
                    widthMeters = input.width.meters() ?: 0.0,
                    heightMeters = input.height.meters() ?: 0.0,
                    sillHeightMeters = if (input.sill == null) 0.0 else input.sill.meters() ?: Double.NaN,
                )
            if (problem != null) forms = forms.copy(opening = input.copy(problem = problem))
        }

        // The name.

        private fun onName(action: NameAction) {
            val naming = forms.naming
            when (action) {
                NameAction.Open -> {
                    if (naming == null) forms = forms.copy(naming = Naming())
                }

                is NameAction.Change -> {
                    if (naming?.isSaving == false) forms = forms.copy(naming = Naming(limitName(action.name)))
                }

                NameAction.Save -> {
                    if (naming?.isSaving == false) save(naming)
                }
            }
        }

        private fun save(naming: Naming) {
            val name = naming.name.trim()
            val model = (scan.state.value as? RoomScanState.Finished)?.model ?: return
            if (nameLength(name) !in MIN_NAME_LENGTH..MAX_NAME_LENGTH) {
                forms = forms.copy(naming = naming.copy(error = NameError.WRONG_LENGTH))
                return
            }
            forms = forms.copy(naming = naming.copy(isSaving = true, error = null))
            viewModelScope.launch {
                when (val result = saver.trySave(name, model)) {
                    is SaveScanResult.Saved -> leave(ScanExit.Saved(result.scanId))
                    SaveScanResult.NotEnoughStorage -> onNotSaved(NameError.NOT_ENOUGH_STORAGE)
                    SaveScanResult.Failed -> onNotSaved(NameError.SAVE_FAILED)
                }
            }
        }

        private fun onNotSaved(error: NameError) {
            forms = forms.copy(naming = forms.naming?.copy(isSaving = false, error = error))
            publish()
        }

        override fun onCleared() {
            scan.close()
            busy.release()
            banners.setSuppressed(false)
        }

        internal companion object {
            private const val OPENED = "opened"
            const val PROCESSING_MILLIS = 1_000L
        }
    }

@Suppress("TooGenericExceptionCaught", "SwallowedException") // Whatever fails, the result stays for another try.
private suspend fun ScanSaver.trySave(
    name: String,
    model: RoomModel,
): SaveScanResult =
    try {
        saveScan(name, model)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        SaveScanResult.Failed
    }

private fun MarkProblem.notice() =
    when (this) {
        MarkProblem.FLOOR_NOT_FOUND -> ScanNotice.Kind.FIND_FLOOR

        MarkProblem.NOT_ON_FLOOR -> ScanNotice.Kind.AIM_AT_FLOOR

        // The hint on the screen tells why.
        MarkProblem.TRACKING_LIMITED -> null

        MarkProblem.TOO_FEW_CORNERS -> ScanNotice.Kind.THREE_CORNERS_NEEDED

        MarkProblem.WALLS_CROSS, MarkProblem.WALL_TOO_SHORT -> ScanNotice.Kind.WALLS_CROSS_OR_SHORT

        MarkProblem.NOT_ON_WALL -> ScanNotice.Kind.NOT_ON_WALL

        MarkProblem.OPENING_TOO_SMALL -> ScanNotice.Kind.OPENING_TOO_SMALL
    }
