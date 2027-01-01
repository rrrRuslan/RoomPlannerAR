package com.roomplannerar.core.ar.placement

import com.roomplannerar.core.ar.setup.CameraPose
import com.roomplannerar.core.ar.setup.Vector3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlacementGeometryTest {
    @Test
    fun arPlacement_moveAPlacedModel_viewPointAndRayMatchTheLens() {
        val pose = CameraPose(Vector3(1.0, 1.5, 2.0), Vector3(0.0, 0.0, -1.0), Vector3(0.0, 1.0, 0.0))
        // Half of the height is 45 degrees up; the lens is a little off the centre.
        val camera = CameraView(pose, scaleX = 2.0, scaleY = 1.0, shiftX = 0.1, shiftY = -0.05)

        val point = camera.point(Vector3(2.0, 3.5, -2.0))!!

        assertEquals(0.4, point.x, 1e-9)
        assertEquals(0.55, point.y, 1e-9)
        assertClose(Vector3(2.0, 3.5, -2.0), camera.ray(point).let { it.at(4.0 / -it.direction.z) })
        assertNull(camera.point(Vector3(1.0, 1.5, 3.0)))
    }

    @Test
    fun arPlacement_modelsAreShownAtRealWorldScale_boxOfATurnedModel() {
        // 2 m wide and 0.5 m deep, the pivot is on the back side as in a wall model.
        val box = ItemBox(center = Vector3(0.0, 0.0, 0.25), halfSize = Vector3(1.0, 0.5, 0.25))
        val position = Vector3(3.0, 1.0, 0.0)
        val alongX = Ray(Vector3(0.0, 1.0, 0.9), Vector3(1.0, 0.0, 0.0))

        // The front looks to +Z, then to -X.
        assertNull(box.distance(alongX, ItemPose(position, 0.0)))
        assertEquals(2.5, box.distance(alongX, ItemPose(position, -90.0))!!, 1e-9)
        assertEquals(-90.0, Vector3(0.0, 0.0, 1.0).turned(-90.0).toYawDegrees(), 1e-9)
        // Behind the camera.
        assertNull(box.distance(Ray(Vector3(9.0, 1.0, 0.0), Vector3(1.0, 0.0, 0.0)), ItemPose(position, -90.0)))
    }
}
