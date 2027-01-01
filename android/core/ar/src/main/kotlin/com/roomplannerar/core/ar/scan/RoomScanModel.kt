package com.roomplannerar.core.ar.scan

import com.roomplannerar.core.ar.model.FloorPoint
import com.roomplannerar.core.ar.model.OpeningType
import com.roomplannerar.core.ar.session.ArSessionModel
import com.roomplannerar.core.ar.session.ArSessionState
import com.roomplannerar.core.ar.session.ArTracking
import com.roomplannerar.core.ar.setup.CameraPose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * [RoomScan] without ARCore. The AR view feeds it with the `on...` functions and draws [plan], [aim], [wallAim] and
 * [openingStart].
 */
@Suppress("TooManyFunctions") // One half is the public API, the other half belongs to the AR view.
internal class RoomScanModel(
    private val units: LengthUnits,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : RoomScan {
    private enum class Phase { TIPS, SCANNING, OVER }

    private val _state = MutableStateFlow<RoomScanState>(RoomScanState.Starting)
    override val state: StateFlow<RoomScanState> = _state.asStateFlow()

    /** Starts the camera and watches it. Its steps of a new design are not used. */
    val session = ArSessionModel()

    var plan = ScanPlan(units, newId)
        private set

    private var floor = FloorLevel()

    /** Null until the floor is found. */
    val floorHeight: Double? get() = floor.height

    /** Where the reticle is on the floor, or null. */
    var aim: FloorPoint? = null
        private set

    /** Where the reticle is on a wall, or null. */
    var wallAim: WallPoint? = null
        private set

    /** The first corner of the opening that the user marks. */
    var openingStart: WallPoint? = null
        private set

    private var phase = Phase.TIPS
    private var step: ScanStep = ScanStep.Corners(CornerReticle.NO_FLOOR)
    private var steadyAim = SteadyAim()
    private var hints = ScanHints()

    private var tracking = ArTracking.INITIALIZING
    private var now = 0L

    /** The camera gives images. */
    private var isLive = false
    private var isClosed = false

    // The AR view.

    /** Give every state of [session] here. */
    fun onSession(state: ArSessionState) {
        if (state is ArSessionState.Failed) {
            isLive = false
            // A scan that was going on is lost, one that did not start may be tried again.
            interrupt()
        }
        publish()
    }

    /** On every camera image; [surfaces] is called only when needed. */
    fun onFrame(
        timeMillis: Long,
        camera: CameraPose,
        tracking: ArTracking,
        surfaces: () -> List<UpwardSurface>,
    ) {
        session.onFrame(timeMillis, camera, tracking)
        // ARCore repeats the last frame while the camera gives nothing.
        if (isClosed || timeMillis <= now) return
        now = timeMillis
        isLive = true
        this.tracking = tracking
        publish()
        if (_state.value !is RoomScanState.Scanning) return
        aim = null
        wallAim = null
        if (step is ScanStep.Corners || step is ScanStep.MarkingOpening) {
            val distance = if (tracking == ArTracking.NORMAL) aim(camera, surfaces) else null
            hints.onFrame(timeMillis, tracking, distance)
        } else {
            hints.pause()
        }
        if (hints.isTrackingLost) interrupt()
        publish()
    }

    /** The background or a call. The result and the tips survive it. */
    fun onPaused() {
        isLive = false
        interrupt()
    }

    /** A new ARCore session has other coordinates. */
    fun onWorldCreated() {
        session.onWorldCreated()
        now = 0
        isLive = false
        interrupt()
    }

    // Commands.

    override fun start() {
        if (isClosed || _state.value != RoomScanState.Tips) return
        phase = Phase.SCANNING
        publish()
    }

    override fun mark(): MarkProblem? {
        val problem =
            when (val current = scanningStep()) {
                is ScanStep.Corners -> markCorner()
                is ScanStep.MarkingOpening -> markOpening(current)
                else -> null
            }
        publish()
        return problem
    }

    override fun undo(): Int {
        var removed = 0
        when (val current = scanningStep()) {
            is ScanStep.Corners, ScanStep.Outline -> {
                removed = plan.undo()
                step = ScanStep.Corners(reticle())
            }

            is ScanStep.MarkingOpening -> {
                openingStart = null
                step = current.copy(isFirstCornerMarked = false)
            }

            else -> {}
        }
        publish()
        return removed
    }

    override fun setWallHeight(meters: Double?) {
        if (scanningStep() != ScanStep.Outline) return
        plan.setHeight(meters)
        publish()
    }

    override fun addOpening(type: OpeningType) = fromOutline { ScanStep.MarkingOpening(type) }

    override fun editOpening(id: String) =
        fromOutline {
            plan.openings.firstOrNull { it.id == id }?.let { ScanStep.EditingOpening(it, isNew = false) }
        }

    override fun saveOpening(
        widthMeters: Double,
        heightMeters: Double,
        sillHeightMeters: Double,
    ): OpeningProblem? {
        val opening = (scanningStep() as? ScanStep.EditingOpening)?.opening ?: return null
        val changed =
            opening.copy(widthMeters = widthMeters, heightMeters = heightMeters, sillHeightMeters = sillHeightMeters)
        return plan.save(changed).also { if (it == null) toOutline() }
    }

    override fun cancelOpening() {
        val current = scanningStep()
        if (current is ScanStep.MarkingOpening || current is ScanStep.EditingOpening) toOutline()
    }

    override fun deleteOpening(id: String) {
        val current = scanningStep()
        if (current != ScanStep.Outline && current !is ScanStep.EditingOpening) return
        plan.delete(id)
        toOutline()
    }

    override fun finish() {
        if (scanningStep() != ScanStep.Outline || plan.height.problem != null) return
        phase = Phase.OVER
        _state.value =
            try {
                RoomScanState.Finished(plan.toRoomModel())
            } catch (_: IllegalArgumentException) {
                RoomScanState.ProcessingFailed
            }
    }

    override fun restart() {
        if (isClosed || phase != Phase.OVER) return
        clear()
        phase = Phase.SCANNING
        session.retry()
        // After the preview the camera has to start again.
        _state.value = RoomScanState.Starting
        publish()
    }

    override fun retry() {
        if (isClosed || _state.value !is RoomScanState.Failed) return
        session.retry()
        publish()
    }

    override fun close() {
        isClosed = true
        session.close()
    }

    // Steps.

    /** Null when the commands of the scan do not work. */
    private fun scanningStep() = step.takeIf { !isClosed && _state.value is RoomScanState.Scanning }

    private fun markCorner(): MarkProblem? {
        val point = aim
        return when {
            tracking != ArTracking.NORMAL -> MarkProblem.TRACKING_LIMITED
            floor.height == null -> MarkProblem.FLOOR_NOT_FOUND
            point == null -> MarkProblem.NOT_ON_FLOOR
            else -> plan.mark(point).also { if (plan.isClosed) step = ScanStep.Outline }
        }
    }

    private fun markOpening(current: ScanStep.MarkingOpening): MarkProblem? {
        val start = openingStart
        val end = wallAim
        return when {
            tracking != ArTracking.NORMAL -> {
                MarkProblem.TRACKING_LIMITED
            }

            end == null -> {
                MarkProblem.NOT_ON_WALL
            }

            start == null -> {
                openingStart = end
                step = current.copy(isFirstCornerMarked = true)
                null
            }

            else -> {
                measure(current.type, start, end)
            }
        }
    }

    private fun measure(
        type: OpeningType,
        start: WallPoint,
        end: WallPoint,
    ): MarkProblem? {
        val opening =
            plan.measure(type, start.wallIndex, start.aim, end.aim) ?: return MarkProblem.OPENING_TOO_SMALL
        openingStart = null
        step = ScanStep.EditingOpening(opening, isNew = true)
        return null
    }

    private fun fromOutline(next: () -> ScanStep?) {
        if (scanningStep() != ScanStep.Outline) return
        step = next() ?: return
        publish()
    }

    private fun toOutline() {
        openingStart = null
        step = ScanStep.Outline
        publish()
    }

    /** The scan that is going on is lost. */
    private fun interrupt() {
        if (isClosed || _state.value !is RoomScanState.Scanning) return
        clear()
        phase = Phase.OVER
        _state.value = RoomScanState.Interrupted
    }

    private fun clear() {
        plan = ScanPlan(units, newId)
        floor = FloorLevel()
        steadyAim = SteadyAim()
        hints = ScanHints()
        aim = null
        wallAim = null
        openingStart = null
        step = ScanStep.Corners(CornerReticle.NO_FLOOR)
    }

    // Frames.

    /** Returns the distance from the phone to the reticle, or null when it is not on a surface. */
    private fun aim(
        camera: CameraPose,
        surfaces: () -> List<UpwardSurface>,
    ): Double? {
        val current = step
        if (current is ScanStep.MarkingOpening) {
            wallAim =
                floor.height?.let { floor ->
                    // The second corner stays on the wall of the first one.
                    when (val start = openingStart) {
                        null -> camera.aimAtWalls(plan.walls, floor)
                        else -> camera.aimAtWall(plan.walls, start.wallIndex, floor)
                    }
                }
            step = current.copy(isOnWall = wallAim != null)
            return wallAim?.aim?.distance
        }
        floor.update(camera.position.y, surfaces(), isFixed = plan.corners.isNotEmpty())
        val hit = floor.height?.let(camera::aimAtFloor)
        aim = hit?.takeIf { it.distance <= RoomScanSpec.MAX_AIM_DISTANCE }?.let { steadyAim.add(now, it.point) }
        return hit?.distance
    }

    private fun reticle(): CornerReticle {
        val point = aim
        return when {
            tracking != ArTracking.NORMAL || floor.height == null -> CornerReticle.NO_FLOOR
            point == null -> CornerReticle.OFF_FLOOR
            plan.closesAt(point) -> CornerReticle.CLOSES_OUTLINE
            else -> CornerReticle.READY
        }
    }

    private fun publish() {
        if (isClosed || phase == Phase.OVER) return
        val current = session.state.value
        // The tips stay without an image, but a scan that has been restarted waits for one.
        if (current is ArSessionState.Running && phase == Phase.SCANNING && !isLive) return
        _state.value =
            when (current) {
                ArSessionState.Starting -> RoomScanState.Starting
                is ArSessionState.Failed -> RoomScanState.Failed(current.error)
                is ArSessionState.Running -> if (phase == Phase.TIPS) RoomScanState.Tips else scanning()
            }
    }

    private fun scanning(): RoomScanState.Scanning {
        // A command may have changed what the reticle does.
        if (step is ScanStep.Corners) step = ScanStep.Corners(reticle())
        return RoomScanState.Scanning(
            step = step,
            hint = hints.hint,
            cornerCount = plan.corners.size,
            wallLengthsMeters = plan.walls.map { it.length },
            wallHeight = plan.height,
            openings = plan.openings,
        )
    }
}
