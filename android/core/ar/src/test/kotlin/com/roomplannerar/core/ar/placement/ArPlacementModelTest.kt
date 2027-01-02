package com.roomplannerar.core.ar.placement

import com.roomplannerar.core.ar.placement.ArPlacementMode.Idle
import com.roomplannerar.core.ar.placement.ArPlacementMode.Loading
import com.roomplannerar.core.ar.placement.ArPlacementMode.Pending
import com.roomplannerar.core.ar.placement.ArPlacementMode.Selected
import com.roomplannerar.core.ar.placement.PlacementSurface.CEILING
import com.roomplannerar.core.ar.placement.PlacementSurface.FLOOR
import com.roomplannerar.core.ar.placement.PlacementSurface.WALL
import com.roomplannerar.core.ar.setup.CameraPose
import com.roomplannerar.core.ar.setup.Vector3
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A synthetic room: the floor at 0, the ceiling at 2.6 m, a wall 4 m in front of the user (-Z) and one 3 m to the
 * right (+X). The user stands at 0, 0 with the phone at 1.5 m.
 */
class ArPlacementModelTest {
    private val placement = ArPlacementModel()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val events = mutableListOf<ArPlacementEvent>()
    private var time = 0L
    private var planes = listOf(floor(), wallAhead(), wallRight(), ceiling())
    private var camera = lookingAt(Vector3(0.0, 0.0, -2.0))

    init {
        scope.launch { placement.events.collect { events += it } }
        placement.onSession(isReady = true, isTracking = true)
    }

    @After
    fun tearDown() = scope.cancel()

    // Add a model from the catalog.

    @Test
    fun arPlacement_addAModelFromTheCatalog_modelHandedOverFromTheCatalog() {
        placement.add(CHAIR)
        assertEquals(Loading(CHAIR), placement.state.value.mode)
        assertNull(placement.reticle)

        load()

        assertEquals(Pending(CHAIR, ReticleState.UNSUITABLE), placement.state.value.mode)
        frame()
        assertClose(Vector3(0.0, 0.0, -2.0), placement.pending!!.pose.position)
        // The front looks to the user.
        assertEquals(0.0, placement.pending!!.pose.yawDegrees, 1e-6)
    }

    @Test
    fun arPlacement_addAModelFromTheCatalog_modelCannotBeShownInTheScene() {
        val chair = place(CHAIR)
        val before = placement.state.value
        placement.add(LAMP)
        placement.onLoadFailed(placement.loading.value!!, ArModelError.NOT_SHOWN)

        assertEquals(before, placement.state.value)
        assertEquals(listOf(chair), placement.items)
        assertEquals(ArPlacementEvent.LoadFailed(LAMP, ArModelError.NOT_SHOWN), events.last())
    }

    @Test
    fun arPlacement_addAModelFromTheCatalog_onlyOneModelIsPendingAndOnlyWhenReady() {
        placement.add(CHAIR)
        placement.add(LAMP)
        assertEquals(Loading(CHAIR), placement.state.value.mode)
        load()
        placement.add(LAMP)
        assertEquals(CHAIR, (placement.state.value.mode as Pending).model)

        val notReady = ArPlacementModel()
        notReady.add(CHAIR)
        assertEquals(Idle, notReady.state.value.mode)
    }

    @Test
    fun arPlacement_addAModelFromTheCatalog_fileOfACancelledModelIsIgnored() {
        placement.add(CHAIR)
        val chair = placement.loading.value!!
        placement.cancel()
        placement.add(CHAIR)

        placement.onLoaded(chair, BOX)
        placement.onLoadFailed(chair, ArModelError.NOT_SHOWN)

        assertEquals(Loading(CHAIR), placement.state.value.mode)
        assertEquals(listOf(ArPlacementEvent.Cancelled(CHAIR)), events)
    }

    // Placement reticle.

    @Test
    fun arPlacement_placementReticle_suitableSurface() {
        pend(CHAIR)
        frame()

        assertClose(Vector3(0.0, 0.0, -2.0), placement.reticle!!.position)
        assertClose(UP, placement.reticle!!.normal)
        assertTrue(placement.reticle!!.fits)
        assertEquals(ReticleState.SUITABLE, reticle())
    }

    @Test
    fun arPlacement_placementReticle_surfaceTooSmallOrNotFound() {
        pend(CHAIR)
        planes = listOf(floor(width = 0.3, length = 0.5, center = Vector3(0.0, 0.0, -2.0)))
        frame()
        assertFalse(placement.reticle!!.fits)
        assertEquals(ReticleState.UNSUITABLE, reticle())

        planes = listOf(floor(width = 0.4, length = 0.4, center = Vector3(0.0, 0.0, -2.0)))
        frame()
        assertTrue(placement.reticle!!.fits)

        planes = emptyList()
        frame()
        assertFalse(placement.reticle!!.fits)
        assertEquals(ReticleState.UNSUITABLE, reticle())
        // In front of the camera and facing it.
        val offset = placement.reticle!!.position - camera.pose.position
        assertClose(camera.pose.forward * 1.5, offset)
        assertClose(camera.pose.forward * -1.0, placement.reticle!!.normal)
    }

    @Test
    fun arPlacement_placementReticle_noReticleWithoutAPendingModel() {
        frame()
        assertNull(placement.reticle)
        place(CHAIR)
        frame()
        assertNull(placement.reticle)
    }

    // Placement surface by model type.

    @Test
    fun arPlacement_placementSurfaceByModelType_floorModelOnRealFurniture() {
        planes = planes + floor(width = 1.0, length = 0.6, center = Vector3(0.0, 0.75, -1.0))
        camera = lookingAt(Vector3(0.0, 0.75, -1.0))

        assertClose(Vector3(0.0, 0.75, -1.0), place(LAMP).pose.position)
    }

    @Test
    fun arPlacement_placementSurfaceByModelType_floorModelOnAWall() {
        camera = lookingAt(Vector3(0.0, 1.5, -4.0))
        pend(CHAIR)
        frames(2_000)

        assertEquals(ReticleState.UNSUITABLE, reticle())
        assertClose(Vector3(0.0, 0.0, 1.0), placement.reticle!!.normal)
        assertFalse(placement.confirm())
    }

    @Test
    fun arPlacement_placementSurfaceByModelType_wallAndCeilingModels() {
        camera = lookingAt(Vector3(3.0, 1.5, -0.5))
        val mirror = place(MIRROR)
        assertClose(Vector3(3.0, 1.5, -0.5), mirror.pose.position)
        // The front looks from the wall into the room, to -X.
        assertEquals(-90.0, mirror.pose.yawDegrees, 1e-6)

        camera = lookingAt(Vector3(0.0, 2.6, -1.0))
        val light = place(CEILING_LIGHT)
        assertClose(Vector3(0.0, 2.6, -1.0), light.pose.position)
    }

    @Test
    fun arPlacement_placementSurfaceByModelType_surfaceSeenFromTheOtherSideDoesNotCount() {
        // A table top above the phone hides nothing: the user sees it from below.
        planes = listOf(floor(center = Vector3(0.0, 2.0, 0.0)), ceiling())
        camera = lookingAt(Vector3(0.0, 2.6, -1.0))
        pend(CEILING_LIGHT)
        frame()
        assertEquals(ReticleState.SUITABLE, reticle())

        // The normal of a wall may point out of the room; the model still looks into it.
        planes = listOf(plane(WALL, Vector3(0.0, 1.5, -4.0), xAxis = Vector3(1.0, 0.0, 0.0), zAxis = UP))
        camera = lookingAt(Vector3(0.0, 1.5, -4.0))
        placement.cancel()
        assertEquals(0.0, place(MIRROR).pose.yawDegrees, 1e-6)
    }

    // Confirm placement.

    @Test
    fun arPlacement_confirmPlacement_modelPlaced() {
        pend(CHAIR)
        frames(1_000)

        assertTrue(placement.confirm())

        val item = ArItem(1, CHAIR, ItemPose(Vector3(0.0, 0.0, -2.0), 0.0))
        assertEquals(Idle, placement.state.value.mode)
        assertItem(
            item,
            placement.state.value.items
                .single(),
        )
        assertItem(item, (events.single() as ArPlacementEvent.Placed).item)
        assertNull(placement.pending)
        assertNull(placement.reticle)
    }

    @Test
    fun arPlacement_confirmPlacement_confirmationRightAfterReachingASurface() {
        pend(CHAIR)
        frame()
        frames(700)
        assertEquals(ReticleState.SUITABLE, reticle())
        assertFalse(placement.confirm())

        frames(100)
        assertEquals(ReticleState.READY, reticle())

        // A moment without the surface starts the time again.
        val room = planes
        planes = emptyList()
        frame()
        planes = room
        frames(700)
        assertEquals(ReticleState.SUITABLE, reticle())
    }

    @Test
    fun arPlacement_confirmPlacement_anotherSurfaceStartsTheTimeAgain() {
        val table = floor(width = 1.0, length = 0.6, center = Vector3(0.0, 0.75, -1.0))
        planes = planes + table
        camera = lookingAt(Vector3(0.0, 0.0, -3.0))
        pend(LAMP)
        frames(700)
        camera = lookingAt(table.center)
        frames(700)
        assertEquals(ReticleState.SUITABLE, reticle())
        frames(200)
        assertEquals(ReticleState.READY, reticle())
    }

    @Test
    fun arPlacement_confirmPlacement_overlappingPlanesOfOneFloorAreOneSurface() {
        pend(CHAIR)
        frame()
        repeat(9) { index ->
            // ARCore sees the floor as two planes, 1 cm apart, and either may be the nearest.
            planes = listOf(floor(), floor(center = Vector3(0.0, if (index % 2 == 0) 0.01 else -0.01, 0.0)))
            frames(100)
        }
        assertEquals(ReticleState.READY, reticle())
    }

    @Test
    fun arPlacement_confirmPlacement_unavailableConfirmationTapped() {
        pend(MIRROR)
        frames(2_000)

        assertFalse(placement.confirm())

        assertEquals(Pending(MIRROR, ReticleState.UNSUITABLE), placement.state.value.mode)
        assertTrue(
            placement.state.value.items
                .isEmpty(),
        )
        assertTrue(events.isEmpty())
    }

    // Cancel a pending model.

    @Test
    fun arPlacement_cancelAPendingModel_pendingModelRemoved() {
        place(CHAIR)
        place(LAMP)
        val items = placement.state.value.items
        pend(SOFA)
        frame()

        placement.cancel()

        assertEquals(ArPlacementState(Idle, items), placement.state.value)
        assertNull(placement.pending)
        assertNull(placement.reticle)
        assertEquals(ArPlacementEvent.Cancelled(SOFA), events.last())
    }

    // Select a placed model.

    @Test
    fun arPlacement_selectAPlacedModel_modelSelectedAndReleased() {
        val chair = place(CHAIR)

        assertTrue(placement.onLongPress(viewPoint(CHAIR_MIDDLE)))
        assertEquals(Selected(chair.id), placement.state.value.mode)

        placement.done()
        assertEquals(Idle, placement.state.value.mode)
    }

    @Test
    fun arPlacement_selectAPlacedModel_gesturesWhileAModelIsSelected() {
        val chair = place(CHAIR)
        camera = lookingAt(Vector3(2.0, 0.0, -2.0))
        val table = place(SOFA)
        placement.onLongPress(viewPoint(CHAIR_MIDDLE))
        val state = placement.state.value
        val onTable = viewPoint(table.pose.position + Vector3(0.0, 0.3, 0.0))

        assertFalse(placement.onMoveStart(onTable, onTable))
        assertFalse(placement.onLongPress(onTable))
        assertFalse(placement.onTurnStart(listOf(onTable)))

        assertEquals(state, placement.state.value)
        assertEquals(Selected(chair.id), state.mode)
    }

    @Test
    fun arPlacement_selectAPlacedModel_longPressWhileAModelIsPending() {
        place(CHAIR)
        pend(LAMP)
        frame()

        assertFalse(placement.onLongPress(viewPoint(CHAIR_MIDDLE)))

        assertEquals(LAMP, (placement.state.value.mode as Pending).model)
    }

    @Test
    fun arPlacement_selectAPlacedModel_nearestModelIsSelectedAndNothingOutsideModels() {
        place(CHAIR)
        camera = lookingAt(Vector3(0.0, 0.0, -1.0))
        val near = place(CHAIR)
        assertFalse(placement.onLongPress(ViewPoint(0.9, 0.9)))
        assertEquals(Idle, placement.state.value.mode)

        camera = lookingAt(CHAIR_MIDDLE)
        frame()
        // The line of sight to the far chair passes the near one.
        placement.onLongPress(viewPoint(CHAIR_MIDDLE))
        assertEquals(Selected(near.id), placement.state.value.mode)
    }

    // Move a placed model.

    @Test
    fun arPlacement_moveAPlacedModel_floorModelDraggedAlongTheFloor() {
        val chair = place(CHAIR)
        val from = viewPoint(CHAIR_MIDDLE)
        assertTrue(placement.onMoveStart(from, from))
        // It does not jump to the finger, which is above its pivot.
        assertClose(Vector3(0.0, 0.0, -2.0), chair.pose.position)

        val shift = viewPoint(Vector3(1.0, 0.0, -2.0)) - viewPoint(Vector3(0.0, 0.0, -2.0))
        placement.onMove(from + shift)
        assertClose(Vector3(1.0, 0.0, -2.0), chair.pose.position)
        placement.onMoveEnd()

        assertClose(
            Vector3(1.0, 0.0, -2.0),
            placement.state.value.items
                .single()
                .pose.position,
        )
        assertEquals(0.0, chair.pose.yawDegrees, 1e-6)
        assertEquals(Idle, placement.state.value.mode)
        // The item is anchored again only now.
        assertEquals(1, chair.placeVersion)
        assertNull(placement.held)
        val moved =
            placement.state.value.items
                .single()
        assertEquals(ArPlacementEvent.Moved(moved), events.last())
    }

    @Test
    fun arPlacement_moveAPlacedModel_wallModelDraggedToAnotherWall() {
        camera = lookingAt(Vector3(0.0, 1.5, -4.0))
        val mirror = place(MIRROR)
        assertEquals(0.0, mirror.pose.yawDegrees, 1e-6)

        val from = ViewPoint(0.0, 0.0)
        placement.onMoveStart(from, from)
        placement.onMove(viewPoint(Vector3(3.0, 1.5, -3.0)))
        placement.onMoveEnd()

        assertClose(Vector3(3.0, 1.5, -3.0), mirror.pose.position)
        assertEquals(-90.0, mirror.pose.yawDegrees, 1e-6)
    }

    @Test
    fun arPlacement_moveAPlacedModel_fingerLeavesSuitableSurfaces() {
        planes = listOf(floor(width = 4.0, length = 4.0))
        camera = lookingAt(Vector3(0.0, 0.0, -1.5))
        val chair = place(CHAIR)
        val down = viewPoint(chair.pose.position)
        placement.onMoveStart(down, down)
        placement.onMove(viewPoint(Vector3(1.0, 0.0, -1.5)))
        placement.onMove(viewPoint(Vector3(3.0, 0.0, -1.5)))
        assertClose(Vector3(1.0, 0.0, -1.5), chair.pose.position)

        // A wall in front of the floor is not a floor either.
        planes = listOf(floor(), wallAhead(z = -1.0))
        placement.onMove(viewPoint(Vector3(0.0, 0.0, -1.2)))
        placement.onMoveEnd()

        assertClose(
            Vector3(1.0, 0.0, -1.5),
            placement.state.value.items
                .single()
                .pose.position,
        )
    }

    @Test
    fun arPlacement_moveAPlacedModel_modelsOverlapWithoutPhysics() {
        val sofa = place(SOFA)
        camera = lookingAt(Vector3(2.0, 0.0, -2.0))
        val chair = place(CHAIR)
        val down = viewPoint(chair.pose.position)
        placement.onMoveStart(down, down)
        placement.onMove(viewPoint(sofa.pose.position))
        placement.onMoveEnd()

        assertClose(sofa.pose.position, chair.pose.position)
        assertClose(Vector3(0.0, 0.0, -2.0), sofa.pose.position)
    }

    @Test
    fun arPlacement_moveAPlacedModel_dragOutsideAnyModel() {
        val chair = place(CHAIR)

        assertFalse(placement.onMoveStart(ViewPoint(0.9, 0.9), viewPoint(CHAIR_MIDDLE)))
        placement.onMove(viewPoint(Vector3(1.0, 0.0, -2.0)))
        placement.onMoveEnd()

        assertClose(Vector3(0.0, 0.0, -2.0), chair.pose.position)
    }

    @Test
    fun arPlacement_moveAPlacedModel_modelFollowsTheFingerWhenThePhoneMoves() {
        val chair = place(CHAIR)
        val down = viewPoint(chair.pose.position)
        placement.onMoveStart(down, down)

        camera = lookingAt(Vector3(0.0, 0.0, -3.0))
        frame()

        assertClose(Vector3(0.0, 0.0, -3.0), chair.pose.position)
    }

    // Rotate a placed model.

    @Test
    fun arPlacement_rotateAPlacedModel_floorModelRotated() {
        val sofa = place(SOFA)
        val onSofa = viewPoint(Vector3(0.0, 0.3, -2.0))
        assertTrue(placement.onTurnStart(listOf(ViewPoint(0.9, 0.9), onSofa)))
        repeat(9) { placement.onTurn(clockwiseDegrees = 10.0) }
        placement.onTurnEnd()

        val pose =
            placement.state.value.items
                .single()
                .pose
        assertEquals(270.0, pose.yawDegrees, 1e-6)
        assertClose(Vector3(0.0, 0.0, -2.0), pose.position)
        assertEquals(1, sofa.placeVersion)
        assertEquals(ArPlacementEvent.Rotated(sofa.toItem()), events.last())
    }

    @Test
    fun arPlacement_moveAPlacedModel_gestureWithoutAChangeIsNotAMove() {
        val chair = place(CHAIR)
        val before = placement.state.value
        val from = viewPoint(CHAIR_MIDDLE)

        placement.onMoveStart(from, from)
        placement.onMoveEnd()
        placement.onTurnStart(listOf(from))
        placement.onTurn(clockwiseDegrees = 0.0)
        placement.onTurnEnd()

        assertEquals(listOf(ArPlacementEvent.Placed(chair.toItem())), events)
        assertEquals(before, placement.state.value)
        assertEquals(0, chair.placeVersion)
        assertNull(placement.held)
    }

    @Test
    fun arPlacement_rotateAPlacedModel_ceilingModelFollowsTheFingersSeenFromBelow() {
        camera = lookingAt(Vector3(0.0, 2.6, -1.0))
        place(CEILING_LIGHT)
        val before =
            placement.state.value.items
                .single()
                .pose.yawDegrees
        placement.onTurnStart(listOf(ViewPoint(0.0, 0.0)))
        placement.onTurn(clockwiseDegrees = 30.0)
        placement.onTurnEnd()

        assertEquals(
            before + 30.0,
            placement.state.value.items
                .single()
                .pose.yawDegrees,
            1e-6,
        )
    }

    @Test
    fun arPlacement_rotateAPlacedModel_wallModelIsNotRotated() {
        camera = lookingAt(Vector3(0.0, 1.5, -4.0))
        val mirror = place(MIRROR)

        assertFalse(placement.onTurnStart(listOf(ViewPoint(0.0, 0.0))))
        placement.onTurn(clockwiseDegrees = 90.0)

        assertEquals(0.0, mirror.pose.yawDegrees, 1e-6)
    }

    // Delete a selected model.

    @Test
    fun arPlacement_deleteASelectedModel_modelDeleted() {
        val chair = place(CHAIR)
        placement.delete()
        assertEquals(1, placement.items.size)

        placement.onLongPress(viewPoint(CHAIR_MIDDLE))
        placement.delete()

        assertEquals(ArPlacementState(), placement.state.value)
        assertTrue(placement.items.isEmpty())
        assertEquals(chair.id, (events.last() as ArPlacementEvent.Deleted).item.id)
        // "Add a model" works again, and the number is not used twice.
        assertEquals(2, place(LAMP).id)
    }

    // Editor state survives interruptions.

    @Test
    fun arPlacement_editorStateSurvivesInterruptions_pendingModelAfterLimitedTracking() {
        pend(CHAIR)
        frames(1_000)
        placement.onSession(isReady = true, isTracking = false)
        assertFalse(placement.isWorking)
        assertFalse(placement.confirm())
        assertEquals(Pending(CHAIR, ReticleState.UNSUITABLE), placement.state.value.mode)

        placement.onSession(isReady = true, isTracking = true)
        frame()
        assertEquals(ReticleState.SUITABLE, reticle())
        frames(800)
        assertTrue(placement.confirm())
    }

    @Test
    fun arPlacement_editorStateSurvivesInterruptions_selectedModelAfterBackgrounding() {
        place(CHAIR)
        placement.onLongPress(viewPoint(CHAIR_MIDDLE))
        val state = placement.state.value

        placement.onSession(isReady = true, isTracking = false)
        placement.onSession(isReady = true, isTracking = true)
        frame()

        assertEquals(state, placement.state.value)
    }

    @Test
    fun arPlacement_editorStateSurvivesInterruptions_gestureEndsWhenTrackingIsLost() {
        val chair = place(CHAIR)
        val down = viewPoint(chair.pose.position)
        placement.onMoveStart(down, down)
        placement.onMove(viewPoint(Vector3(1.0, 0.0, -2.0)))

        placement.onSession(isReady = true, isTracking = false)
        placement.onMove(viewPoint(Vector3(0.5, 0.0, -2.0)))

        assertFalse(placement.onLongPress(viewPoint(chair.pose.position)))
        assertClose(
            Vector3(1.0, 0.0, -2.0),
            placement.state.value.items
                .single()
                .pose.position,
        )
        assertClose(Vector3(1.0, 0.0, -2.0), chair.pose.position)
    }

    private fun place(model: ArModel): SceneItem {
        pend(model)
        frame()
        frames(800)
        assertTrue(placement.confirm())
        return placement.items.last()
    }

    private fun pend(model: ArModel) {
        placement.add(model)
        load()
    }

    private fun load() {
        val item = placement.loading.value
        assertNotNull(item)
        placement.onLoaded(item!!, if (item.model == SOFA) SOFA_BOX else BOX)
    }

    private fun reticle() = (placement.state.value.mode as Pending).reticle

    private fun frames(millis: Long) = repeat((millis / 100).toInt()) { frame() }

    private fun frame() {
        time += 100
        placement.onFrame(time, camera) { planes }
    }

    private fun viewPoint(position: Vector3) = camera.point(position)!!

    private fun assertItem(
        expected: ArItem,
        actual: ArItem,
    ) {
        assertEquals(expected.id, actual.id)
        assertEquals(expected.model, actual.model)
        assertClose(expected.pose.position, actual.pose.position)
        assertEquals(expected.pose.yawDegrees, actual.pose.yawDegrees, 1e-6)
    }

    private companion object {
        val UP = Vector3(0.0, 1.0, 0.0)
        val CHAIR = ArModel("oslo-chair", File("chair.glb"), FLOOR)
        val LAMP = ArModel("lamp", File("lamp.glb"), FLOOR)
        val SOFA = ArModel("sofa", File("sofa.glb"), FLOOR)
        val MIRROR = ArModel("mirror", File("mirror.glb"), WALL)
        val CEILING_LIGHT = ArModel("light", File("light.glb"), CEILING)

        /** 60 x 80 x 60 cm on the floor. */
        val BOX = ItemBox(center = Vector3(0.0, 0.4, 0.0), halfSize = Vector3(0.3, 0.4, 0.3))
        val SOFA_BOX = ItemBox(center = Vector3(0.0, 0.4, 0.0), halfSize = Vector3(1.0, 0.4, 0.45))
        val CHAIR_MIDDLE = Vector3(0.0, 0.4, -2.0)

        fun floor(
            width: Double = 10.0,
            length: Double = 10.0,
            center: Vector3 = Vector3(0.0, 0.0, 0.0),
        ) = plane(FLOOR, center, Vector3(1.0, 0.0, 0.0), Vector3(0.0, 0.0, 1.0), width, length)

        fun ceiling() =
            plane(CEILING, Vector3(0.0, 2.6, 0.0), xAxis = Vector3(1.0, 0.0, 0.0), zAxis = Vector3(0.0, 0.0, -1.0))

        fun wallAhead(z: Double = -4.0) =
            plane(WALL, Vector3(0.0, 1.5, z), xAxis = Vector3(1.0, 0.0, 0.0), zAxis = UP * -1.0)

        fun wallRight() = plane(WALL, Vector3(3.0, 1.5, 0.0), xAxis = Vector3(0.0, 0.0, 1.0), zAxis = UP * -1.0)

        fun plane(
            type: PlacementSurface,
            center: Vector3,
            xAxis: Vector3,
            zAxis: Vector3,
            width: Double = 10.0,
            length: Double = 10.0,
        ): SurfacePlane {
            val x = width / 2
            val z = length / 2
            return SurfacePlane(type, center, xAxis, zAxis, width, length, listOf(-x to -z, x to -z, x to z, -x to z))
        }

        /** The phone at 1.5 m with a lens of a usual phone. */
        fun lookingAt(target: Vector3): CameraView {
            val position = Vector3(0.0, 1.5, 0.0)
            val forward = (target - position).normalized()
            val right = forward.cross(UP).normalized()
            return CameraView(CameraPose(position, forward, right.cross(forward)), 3.2, 1.6).also {
                check(it.point(target) != null)
            }
        }
    }
}

internal fun assertClose(
    expected: Vector3,
    actual: Vector3,
) = assertTrue("$expected != $actual", (expected - actual).let { it.dot(it) } < 1e-8)
