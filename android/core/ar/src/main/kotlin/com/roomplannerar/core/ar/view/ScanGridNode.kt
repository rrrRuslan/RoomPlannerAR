package com.roomplannerar.core.ar.view

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.core.graphics.createBitmap
import com.google.android.filament.Engine
import com.google.android.filament.Material
import com.roomplannerar.core.ar.setup.ScanGrid
import com.roomplannerar.core.ar.setup.ScanGridSpec
import com.roomplannerar.core.ar.setup.Vector3
import io.github.sceneview.ar.ARSceneScope
import io.github.sceneview.geometries.Geometry
import io.github.sceneview.geometries.UvCoordinate
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.math.Position
import io.github.sceneview.node.GeometryNode
import io.github.sceneview.safeDestroyGeometry
import io.github.sceneview.safeDestroyTexture
import io.github.sceneview.texture.ImageTexture

/**
 * Draws the cells of [grid] that are not covered yet; covered cells disappear and show the room
 * (docs/design/screens/ar-session.md, 3.4). [coveredCount] tells that the cells have changed.
 */
@Composable
internal fun ARSceneScope.ScanGridNode(
    grid: ScanGrid,
    coveredCount: Int,
) {
    key(grid) {
        val cells = remember { ScanGridCells(engine, materialLoader, grid) }
        // Before the node: effects leave in the reverse order, and the node uses the geometry.
        DisposableEffect(cells) { onDispose(cells::destroy) }
        SideEffect { cells.update(coveredCount) }
        // It destroys its child too.
        Node(apply = { addChildNode(cells.node) })
    }
}

private class ScanGridCells(
    private val engine: Engine,
    materialLoader: MaterialLoader,
    private val grid: ScanGrid,
) {
    private var drawnCount = grid.coveredCount
    private val texture = ImageTexture.Builder().bitmap(cellBitmap()).build(engine)
    private val geometry =
        Geometry
            .Builder()
            .vertices(cellVertices(grid))
            .indices(uncoveredCells(grid))
            .build(engine)
    val node =
        GeometryNode(
            engine = engine,
            geometry = geometry,
            materialInstance =
                materialLoader.createImageInstance(texture).apply {
                    // Both faces: the user may walk around the grid.
                    setCullingMode(Material.CullingMode.NONE)
                },
            destroyMaterialsOnDispose = true,
        ) {
            castShadows(false)
            receiveShadows(false)
        }

    fun update(coveredCount: Int) {
        if (drawnCount == coveredCount) return
        drawnCount = coveredCount
        geometry.setPrimitivesIndices(engine, listOf(uncoveredCells(grid)))
    }

    fun destroy() {
        engine.safeDestroyGeometry(geometry)
        engine.safeDestroyTexture(texture)
    }
}

/** Four corners of every cell in world space, row by row from the bottom. */
internal fun cellVertices(grid: ScanGrid): List<Geometry.Vertex> {
    val side = ScanGridSpec.SIZE / ScanGridSpec.CELLS_PER_SIDE
    val up = Vector3(0.0, 1.0, 0.0)
    return (0 until ScanGridSpec.CELLS_PER_SIDE * ScanGridSpec.CELLS_PER_SIDE).flatMap { cell ->
        val column = cell % ScanGridSpec.CELLS_PER_SIDE
        val row = cell / ScanGridSpec.CELLS_PER_SIDE
        CORNERS.map { (x, y) ->
            val point =
                grid.center +
                    grid.right * ((column + x) * side - ScanGridSpec.SIZE / 2) +
                    up * ((row + y) * side - ScanGridSpec.SIZE / 2)
            Geometry.Vertex(
                position = Position(point.x.toFloat(), point.y.toFloat(), point.z.toFloat()),
                uvCoordinate = UvCoordinate(x.toFloat(), y.toFloat()),
            )
        }
    }
}

/**
 * Two triangles for every cell. A covered cell has empty ones: with the same number of indices SceneView updates
 * its buffer and does not build new ones on every frame.
 */
internal fun uncoveredCells(grid: ScanGrid): List<Int> =
    (0 until ScanGridSpec.CELLS_PER_SIDE * ScanGridSpec.CELLS_PER_SIDE).flatMap { cell ->
        val first = cell * CORNERS.size
        if (grid.isCovered(cell % ScanGridSpec.CELLS_PER_SIDE, cell / ScanGridSpec.CELLS_PER_SIDE)) {
            TRIANGLES.map { first }
        } else {
            TRIANGLES.map { first + it }
        }
    }

/** Neighbour cells share the frame, so a half of its width is enough. */
private fun cellBitmap(): Bitmap =
    createBitmap(CELL_PIXELS, CELL_PIXELS).apply {
        val canvas = Canvas(this)
        canvas.drawColor(SCRIM)
        val frame =
            Paint().apply {
                style = Paint.Style.STROKE
                strokeWidth = FRAME_PIXELS
                color = ON_IMAGE
            }
        canvas.drawRect(0f, 0f, CELL_PIXELS.toFloat(), CELL_PIXELS.toFloat(), frame)
    }

private val CORNERS = listOf(0 to 0, 1 to 0, 1 to 1, 0 to 1)
private val TRIANGLES = listOf(0, 1, 2, 0, 2, 3)
private const val CELL_PIXELS = 64
private const val FRAME_PIXELS = 6f

// The tokens scrim and onImage, the same in both themes.
internal const val SCRIM = 0x80020203.toInt()
internal const val ON_IMAGE = 0xFFFFFFFF.toInt()
