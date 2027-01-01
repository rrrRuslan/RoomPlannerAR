package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.model.RoomModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [RoomScan] without a camera. Commands are recorded in [commands] and move the steps like the real scan, but check
 * and measure nothing: what the phone or a check decides is set with [emit], [markProblem], [openingProblem],
 * [removedOpenings] and [result].
 */
@Suppress("TooManyFunctions") // As the interface.
class FakeRoomScan(
    initial: RoomScanState = RoomScanState.Starting,
) : RoomScan {
    private val _state = MutableStateFlow(initial)
    override val state: StateFlow<RoomScanState> = _state.asStateFlow()

    /** Names of the called commands, in order. */
    val commands = mutableListOf<String>()

    /** The next answers of [mark], [saveOpening] and [undo]. */
    var markProblem: MarkProblem? = null
    var openingProblem: OpeningProblem? = null
    var removedOpenings = 0

    /** What [finish] gives; without it the processing fails. */
    var result: RoomModel? = null

    var wallHeightMeters: Double? = null
        private set
    var savedOpening: ScanOpening? = null
        private set
    var isClosed = false
        private set

    fun emit(state: RoomScanState) {
        if (!isClosed) _state.value = state
    }

    override fun start() {
        commands += "start"
        if (_state.value == RoomScanState.Tips) emit(RoomScanState.Scanning())
    }

    override fun mark(): MarkProblem? {
        commands += "mark"
        return markProblem
    }

    override fun undo(): Int {
        commands += "undo"
        return removedOpenings
    }

    override fun setWallHeight(meters: Double?) {
        commands += "setWallHeight"
        wallHeightMeters = meters
    }

    override fun addOpening(type: OpeningType) {
        commands += "addOpening"
        move { it.copy(step = ScanStep.MarkingOpening(type)) }
    }

    override fun editOpening(id: String) {
        commands += "editOpening"
        move { scan -> scan.copy(step = ScanStep.EditingOpening(scan.openings.first { it.id == id }, isNew = false)) }
    }

    override fun saveOpening(
        widthMeters: Double,
        heightMeters: Double,
        sillHeightMeters: Double,
    ): OpeningProblem? {
        commands += "saveOpening"
        val opening = ((_state.value as? RoomScanState.Scanning)?.step as? ScanStep.EditingOpening)?.opening
        if (opening == null || openingProblem != null) return openingProblem
        val saved =
            opening.copy(widthMeters = widthMeters, heightMeters = heightMeters, sillHeightMeters = sillHeightMeters)
        savedOpening = saved
        move { scan ->
            scan.copy(step = ScanStep.Outline, openings = scan.openings.filter { it.id != saved.id } + saved)
        }
        return null
    }

    override fun cancelOpening() {
        commands += "cancelOpening"
        move { it.copy(step = ScanStep.Outline) }
    }

    override fun deleteOpening(id: String) {
        commands += "deleteOpening"
        move { scan -> scan.copy(step = ScanStep.Outline, openings = scan.openings.filter { it.id != id }) }
    }

    override fun finish() {
        commands += "finish"
        if ((_state.value as? RoomScanState.Scanning)?.canFinish != true) return
        emit(result?.let { RoomScanState.Finished(it) } ?: RoomScanState.ProcessingFailed)
    }

    override fun restart() {
        commands += "restart"
        emit(RoomScanState.Scanning())
    }

    override fun retry() {
        commands += "retry"
        if (_state.value is RoomScanState.Failed) emit(RoomScanState.Starting)
    }

    override fun close() {
        commands += "close"
        isClosed = true
    }

    private fun move(change: (RoomScanState.Scanning) -> RoomScanState.Scanning) {
        (_state.value as? RoomScanState.Scanning)?.let { emit(change(it)) }
    }
}
