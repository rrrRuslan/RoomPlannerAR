package com.roomplannerar.core.ar.placement

import com.roomplannerar.core.ar.setup.Vector3
import com.roomplannerar.core.ar.setup.heading
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** A model in the scene as it is now, also in the middle of a gesture. The AR view draws it. */
internal class SceneItem(
    val id: Int,
    val model: ArModel,
) {
    /** From the file; set before the item can be seen. */
    var box = ItemBox(Vector3(0.0, 0.0, 0.0), Vector3(0.0, 0.0, 0.0))
    var pose = ItemPose(Vector3(0.0, 0.0, 0.0), 0.0)

    /** The plane it stands on, [SurfacePlane.source]. */
    var surface: Any? = null

    /** Grows when the user has put the item to another place: the AR view has to anchor it again. */
    var placeVersion = 0

    fun toItem() = ArItem(id, model, pose)
}

/** Where to draw the reticle: flat on a surface with [normal], or facing the camera when there is none. */
internal data class Reticle(
    val position: Vector3,
    val normal: Vector3,
    val fits: Boolean,
)

/**
 * [ArPlacement] without ARCore: the session tells whether it works with [onSession], the AR view gives the frames, the
 * loaded files and the touches.
 */
@Suppress("TooManyFunctions") // One part is the public API, the others belong to the AR view and the session.
internal class ArPlacementModel :
    ArPlacement,
    ItemGestures {
    private val _state = MutableStateFlow(ArPlacementState())
    override val state: StateFlow<ArPlacementState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<ArPlacementEvent>(extraBufferCapacity = EVENT_BUFFER)
    override val events: SharedFlow<ArPlacementEvent> = _events.asSharedFlow()

    private val _loading = MutableStateFlow<SceneItem?>(null)

    /** The item whose file the AR view has to load now. */
    val loading: StateFlow<SceneItem?> = _loading.asStateFlow()

    /** The loaded item at the reticle. */
    var pending: SceneItem? = null
        private set

    private val placed = mutableListOf<SceneItem>()
    val items: List<SceneItem> get() = placed

    /** Null while there is nothing to place. */
    var reticle: Reticle? = null
        private set

    /** False while the tracking is limited: the scene is hidden and does not react to touches. */
    var isWorking = false
        private set

    /** The item that the user moves or turns now. */
    val held: SceneItem? get() = moved ?: turned

    private val reticleState get() = (_state.value.mode as? ArPlacementMode.Pending)?.reticle

    private var isReady = false
    private var nextId = 1

    private var camera: CameraView? = null
    private var surfaces: () -> List<SurfacePlane> = { emptyList() }

    private var suitableHit: SurfaceHit? = null
    private var suitableSince = 0L

    private var moved: SceneItem? = null
    private var turned: SceneItem? = null
    private var hasGestureChanged = false

    /** From the finger to the pivot of the moved item, so that the item does not jump under the finger. */
    private var grip = ViewPoint(0.0, 0.0)
    private var finger = ViewPoint(0.0, 0.0)

    // The session.

    /** [isReady]: the setup of the scene is over; [isTracking]: the tracking is normal. */
    fun onSession(
        isReady: Boolean,
        isTracking: Boolean,
    ) {
        this.isReady = isReady
        isWorking = isReady && isTracking
        if (isWorking) return
        endGestures()
        suitableHit = null
        setReticle(ReticleState.UNSUITABLE)
    }

    /** The coordinates of the session mean nothing any more. */
    fun clear() {
        _loading.value = null
        dropPending()
        placed.clear()
        moved = null
        turned = null
        hasGestureChanged = false
        _state.value = ArPlacementState()
    }

    // The AR view.

    /** On every camera image. [surfaces] is called only when needed. */
    fun onFrame(
        timeMillis: Long,
        camera: CameraView,
        surfaces: () -> List<SurfacePlane>,
    ) {
        if (!isWorking) return
        this.camera = camera
        this.surfaces = surfaces
        pending?.let { aim(it, timeMillis) }
        // The phone moves too.
        if (moved != null) moveToFinger()
    }

    fun onLoaded(
        item: SceneItem,
        box: ItemBox,
    ) {
        if (_loading.value !== item) return
        _loading.value = null
        item.box = box
        pending = item
        setMode(ArPlacementMode.Pending(item.model, ReticleState.UNSUITABLE))
    }

    fun onLoadFailed(
        item: SceneItem,
        error: ArModelError,
    ) {
        if (_loading.value !== item) return
        _loading.value = null
        setMode(ArPlacementMode.Idle)
        _events.tryEmit(ArPlacementEvent.LoadFailed(item.model, error))
    }

    // Commands.

    override fun add(model: ArModel) {
        if (!isReady || _state.value.mode != ArPlacementMode.Idle) return
        endGestures()
        setMode(ArPlacementMode.Loading(model))
        _loading.value = SceneItem(nextId++, model)
    }

    override fun confirm(): Boolean {
        val item = pending.takeIf { reticleState == ReticleState.READY } ?: return false
        dropPending()
        placed += item
        showItems()
        _events.tryEmit(ArPlacementEvent.Placed(item.toItem()))
        return true
    }

    override fun cancel() {
        val item = pending ?: _loading.value ?: return
        _loading.value = null
        dropPending()
        setMode(ArPlacementMode.Idle)
        _events.tryEmit(ArPlacementEvent.Cancelled(item.model))
    }

    override fun done() {
        if (_state.value.mode is ArPlacementMode.Selected) setMode(ArPlacementMode.Idle)
    }

    override fun delete() {
        val mode = _state.value.mode as? ArPlacementMode.Selected ?: return
        val item = placed.first { it.id == mode.itemId }
        placed -= item
        showItems()
        _events.tryEmit(ArPlacementEvent.Deleted(item.toItem()))
    }

    // Touches.

    override fun onLongPress(at: ViewPoint): Boolean {
        val item = itemAt(at) ?: return false
        setMode(ArPlacementMode.Selected(item.id))
        return true
    }

    override fun onMoveStart(
        down: ViewPoint,
        at: ViewPoint,
    ): Boolean {
        val item = itemAt(down) ?: return false
        // A pivot behind the camera cannot follow the finger, then the item comes to the finger itself.
        grip = camera?.point(item.pose.position)?.minus(at) ?: ViewPoint(0.0, 0.0)
        moved = item
        onMove(at)
        return true
    }

    override fun onMove(at: ViewPoint) {
        finger = at
        moveToFinger()
    }

    override fun onMoveEnd() = endGestures()

    override fun onTurnStart(points: List<ViewPoint>): Boolean {
        val item = points.firstNotNullOfOrNull(::itemAt)
        if (item == null || item.model.surface == PlacementSurface.WALL) return false
        turned = item
        return true
    }

    override fun onTurn(clockwiseDegrees: Double) {
        val item = turned ?: return
        // The user sees a ceiling item from below.
        val turn = if (item.model.surface == PlacementSurface.CEILING) clockwiseDegrees else -clockwiseDegrees
        if (turn == 0.0) return
        item.pose = item.pose.copy(yawDegrees = (item.pose.yawDegrees + turn).mod(FULL_TURN))
        hasGestureChanged = true
    }

    override fun onTurnEnd() = endGestures()

    private fun itemAt(point: ViewPoint): SceneItem? {
        val canReact = isWorking && _state.value.mode == ArPlacementMode.Idle
        val ray = camera.takeIf { canReact }?.ray(point) ?: return null
        return placed
            .mapNotNull { item -> item.box.distance(ray, item.pose)?.let { item to it } }
            .minByOrNull { it.second }
            ?.first
    }

    private fun moveToFinger() {
        val item = moved ?: return
        val hit =
            camera
                ?.let { surfaces().hit(it.ray(finger + grip)) }
                ?.takeIf { it.plane.type == item.model.surface && !it.point.isAt(item.pose.position) } ?: return
        val isWall = item.model.surface == PlacementSurface.WALL
        item.pose = ItemPose(hit.point, if (isWall) hit.normal.toYawDegrees() else item.pose.yawDegrees)
        item.surface = hit.plane.source
        hasGestureChanged = true
    }

    private fun Vector3.isAt(other: Vector3) = (this - other).let { it.dot(it) } < SAME_PLACE * SAME_PLACE

    private fun endGestures() {
        val item = held ?: return
        val isMove = item === moved
        val hasChanged = hasGestureChanged
        moved = null
        turned = null
        hasGestureChanged = false
        if (!hasChanged) return
        item.placeVersion++
        showItems()
        _events.tryEmit(
            if (isMove) ArPlacementEvent.Moved(item.toItem()) else ArPlacementEvent.Rotated(item.toItem()),
        )
    }

    private fun aim(
        item: SceneItem,
        timeMillis: Long,
    ) {
        val camera = checkNotNull(camera)
        val ray = camera.ray(ViewPoint(0.0, 0.0))
        val hit = surfaces().hit(ray)
        val isOnType = hit != null && hit.plane.type == item.model.surface
        val fits = isOnType && hit.plane.isLargeEnough
        val toUser = camera.pose.heading() * -1.0
        reticle = Reticle(hit?.point ?: ray.at(DISTANCE_WITHOUT_SURFACE), hit?.normal ?: (ray.direction * -1.0), fits)
        val front = if (isOnType && item.model.surface == PlacementSurface.WALL) hit.normal else toUser
        item.pose = ItemPose(checkNotNull(reticle).position, front.toYawDegrees())
        item.surface = hit?.plane?.source

        val before = suitableHit
        suitableHit = hit.takeIf { fits }
        if (hit == null || !fits) {
            setReticle(ReticleState.UNSUITABLE)
        } else {
            if (before == null || !hit.continues(before)) suitableSince = timeMillis
            val isLongEnough = timeMillis - suitableSince >= MILLIS_TO_READY
            setReticle(if (isLongEnough) ReticleState.READY else ReticleState.SUITABLE)
        }
    }

    private fun dropPending() {
        pending = null
        reticle = null
        suitableHit = null
    }

    private fun setReticle(reticle: ReticleState) {
        val mode = _state.value.mode as? ArPlacementMode.Pending ?: return
        setMode(mode.copy(reticle = reticle))
    }

    private fun setMode(mode: ArPlacementMode) {
        _state.value = _state.value.copy(mode = mode)
    }

    /** Nothing is pending or selected after a placing, a gesture and a deletion. */
    private fun showItems() {
        _state.value = ArPlacementState(items = placed.map(SceneItem::toItem))
    }

    private companion object {
        /** `ar-placement`, "Confirm placement". */
        const val MILLIS_TO_READY = 800L
        const val DISTANCE_WITHOUT_SURFACE = 1.5
        const val FULL_TURN = 360.0

        /** Meters: less is only the inaccuracy of the calculation. */
        const val SAME_PLACE = 1e-6
        const val EVENT_BUFFER = 16
    }
}
