package com.roomplannerar.core.ar.view

import android.view.Surface
import com.roomplannerar.core.ar.setup.CameraPose
import com.roomplannerar.core.ar.setup.GridPoint
import com.roomplannerar.core.ar.setup.ScanGrid
import com.roomplannerar.core.ar.setup.Vector3
import io.github.sceneview.math.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanGridNodeTest {
    private val grid =
        ScanGrid.inFrontOf(CameraPose(Vector3(0.0, 1.5, 0.0), Vector3(0.0, 0.0, -1.0), Vector3(0.0, 1.0, 0.0)))

    @Test
    fun arSessionSetup_surroundingsScanProgress_gridIsInFrontOfThePhone() {
        val positions = cellVertices(grid).map { it.position }

        assertEquals(1600 * 4, positions.size)
        // Bottom left and top right corners.
        assertEquals(Position(-2f, -1f, -2.5f), positions.first())
        assertEquals(Position(2f, 3f, -2.5f), positions[positions.size - 2])
    }

    @Test
    fun arSessionSetup_surroundingsScanProgress_coveredCellsAreNotDrawn() {
        assertEquals(1600, visibleCells().size)

        grid.cover(GridPoint(-1.0, 0.0), GridPoint(1.0, 0.0))

        val visible = visibleCells()
        assertTrue(grid.coveredCount > 0)
        assertEquals(1600 - grid.coveredCount, visible.size)
        assertTrue(visible.none { cell -> grid.isCovered(column = cell % 40, row = cell / 40) })
        // The number does not change, so the buffer is reused.
        assertEquals(1600 * 6, uncoveredCells(grid).size)
    }

    @Test
    fun arSessionSetup_startViewSnapshotStaysPrivate_snapshotIsUpright() {
        assertEquals(90, imageRotation(sensorOrientation = 90, displayRotation = Surface.ROTATION_0))
        assertEquals(270, imageRotation(sensorOrientation = 270, displayRotation = Surface.ROTATION_0))
        assertEquals(0, imageRotation(sensorOrientation = 90, displayRotation = Surface.ROTATION_90))
        assertEquals(180, imageRotation(sensorOrientation = 90, displayRotation = Surface.ROTATION_270))
    }

    /** Cells with triangles that are not empty. */
    private fun visibleCells(): List<Int> =
        uncoveredCells(grid)
            .chunked(6)
            .withIndex()
            .filter { it.value.distinct().size == 4 }
            .map { it.index }
}
