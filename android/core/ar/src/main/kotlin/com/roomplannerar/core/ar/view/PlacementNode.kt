package com.roomplannerar.core.ar.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.createBitmap
import com.google.android.filament.Engine
import com.google.android.filament.Material
import com.google.android.filament.gltfio.FilamentInstance
import com.roomplannerar.core.ar.modelfile.DamagedModelException
import com.roomplannerar.core.ar.modelfile.MaterialColors
import com.roomplannerar.core.ar.modelfile.PlaceableGlb
import com.roomplannerar.core.ar.placement.ArModelError
import com.roomplannerar.core.ar.placement.ArPlacementMode
import com.roomplannerar.core.ar.placement.ArPlacementModel
import com.roomplannerar.core.ar.placement.ItemBox
import com.roomplannerar.core.ar.placement.ItemPose
import com.roomplannerar.core.ar.placement.Reticle
import com.roomplannerar.core.ar.placement.SceneItem
import com.roomplannerar.core.ar.placement.cross
import com.roomplannerar.core.ar.placement.normalized
import com.roomplannerar.core.ar.setup.Vector3
import dev.romainguy.kotlin.math.Float3
import dev.romainguy.kotlin.math.Float4
import dev.romainguy.kotlin.math.Mat4
import dev.romainguy.kotlin.math.Quaternion
import io.github.sceneview.SceneScope
import io.github.sceneview.geometries.Geometry
import io.github.sceneview.geometries.UvCoordinate
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.loaders.ModelLoader
import io.github.sceneview.math.Position
import io.github.sceneview.node.GeometryNode
import io.github.sceneview.node.ModelNode
import io.github.sceneview.node.Node
import io.github.sceneview.safeDestroyGeometry
import io.github.sceneview.safeDestroyTexture
import io.github.sceneview.texture.ImageTexture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.InvalidPathException

/** Loads and draws the models and the reticle of [placement]. */
@Composable
internal fun SceneScope.PlacementNode(placement: ArPlacementModel) {
    val context = LocalContext.current
    key(placement) {
        val scene = remember { PlacementScene(engine, modelLoader, materialLoader) }
        // Before the node: effects leave in the reverse order, and the node uses the geometry of the reticle.
        DisposableEffect(scene) { onDispose(scene::destroy) }
        // It destroys its children too.
        Node(
            apply = {
                addChildNode(scene.root)
                onFrame = { scene.update(placement) }
            },
        )
        LaunchedEffect(scene) {
            placement.loading.collectLatest { item -> if (item != null) scene.load(context, placement, item) }
        }
    }
}

private class PlacementScene(
    private val engine: Engine,
    private val modelLoader: ModelLoader,
    materialLoader: MaterialLoader,
) {
    val root = Node(engine)
    private val models = mutableMapOf<Int, ItemNode>()
    private val suitable = ReticleImage(engine, materialLoader, fits = true)
    private val unsuitable = ReticleImage(engine, materialLoader, fits = false)

    init {
        root.addChildNode(suitable.node)
        root.addChildNode(unsuitable.node)
    }

    suspend fun load(
        context: Context,
        placement: ArPlacementModel,
        item: SceneItem,
    ) {
        val copy = File(context.cacheDir, "placement-${item.id}.glb")
        val error =
            try {
                val colors =
                    withContext(Dispatchers.IO) { PlaceableGlb.read(item.model.file).also { it.write(copy) }.colors }
                val node = ItemNode(modelLoader.awaitModelInstance(copy.path), colors)
                models[item.id] = node
                root.addChildNode(node.node)
                placement.onLoaded(item, node.box())
                null
            } catch (failure: IOException) {
                failure to ArModelError.FILE_NOT_READ
            } catch (failure: InvalidPathException) {
                failure to ArModelError.FILE_NOT_READ
            } catch (failure: DamagedModelException) {
                failure to ArModelError.NOT_SHOWN
            } catch (failure: OutOfMemoryError) {
                failure to ArModelError.NOT_SHOWN
            } catch (failure: IllegalArgumentException) {
                failure to ArModelError.NOT_SHOWN
            } catch (failure: IllegalStateException) {
                // CancellationException is one too: the user has cancelled, or the screen is closed.
                currentCoroutineContext().ensureActive()
                failure to ArModelError.NOT_SHOWN
            } finally {
                copy.delete()
            }
        if (error == null) return
        // Only the class: a message may have the path.
        Log.w(TAG, "Model not shown: ${error.first.javaClass.simpleName}")
        placement.onLoadFailed(item, error.second)
    }

    fun update(placement: ArPlacementModel) {
        root.isVisible = placement.isWorking
        val pending = placement.pending
        val items = placement.items + listOfNotNull(pending)
        (models.keys - items.map { it.id }.toSet()).forEach { id -> models.remove(id)?.let(::remove) }
        val selected = (placement.state.value.mode as? ArPlacementMode.Selected)?.itemId
        items.forEach { item ->
            models[item.id]?.show(item.pose, isTranslucent = item === pending, isSelected = item.id == selected)
        }
        val reticle = placement.reticle
        suitable.show(reticle?.takeIf { it.fits })
        unsuitable.show(reticle?.takeIf { !it.fits })
    }

    /** After the nodes. */
    fun destroy() {
        suitable.destroy()
        unsuitable.destroy()
    }

    private fun remove(item: ItemNode) {
        root.removeChildNode(item.node)
        val model = item.node.model
        item.node.destroy()
        modelLoader.destroyModel(model)
    }
}

private class ItemNode(
    instance: FilamentInstance,
    private val colors: List<MaterialColors>,
) {
    /** 1:1, the file is in meters and its origin is the pivot. */
    val node = ModelNode(modelInstance = instance, autoAnimate = false)
    private var look: Pair<Boolean, Boolean>? = null

    init {
        node.materialInstances.flatten().forEach { it.setDepthWrite(true) }
    }

    fun box(): ItemBox {
        val box = node.boundingBox
        return ItemBox(box.center.toVector(), box.halfExtent.toVector())
    }

    fun show(
        pose: ItemPose,
        isTranslucent: Boolean,
        isSelected: Boolean,
    ) {
        node.position = pose.position.toPosition()
        node.quaternion = Quaternion.fromAxisAngle(Float3(y = 1f), pose.yawDegrees.toFloat())
        val newLook = isTranslucent to isSelected
        if (look == newLook) return
        look = newLook
        node.materialInstances.flatten().forEach { material ->
            val color = material.name.toIntOrNull()?.let(colors::getOrNull) ?: return@forEach
            val (red, green, blue, alpha) = color.base
            material.setParameter(
                "baseColorFactor",
                red,
                green,
                blue,
                if (isTranslucent) alpha * PENDING_ALPHA else alpha,
            )
            val (glowRed, glowGreen, glowBlue) =
                if (isSelected) color.emissive.zip(SELECTED_GLOW, Float::plus) else color.emissive
            material.setParameter("emissiveFactor", glowRed, glowGreen, glowBlue)
        }
    }
}

/** A ring with a dot where the model can stand, a broken ring with a cross where it cannot. Always over the models. */
private class ReticleImage(
    private val engine: Engine,
    materialLoader: MaterialLoader,
    fits: Boolean,
) {
    private val texture = ImageTexture.Builder().bitmap(reticleBitmap(fits)).build(engine)
    private val geometry =
        Geometry
            .Builder()
            .vertices(
                listOf(0 to 0, 1 to 0, 1 to 1, 0 to 1).map { (x, y) ->
                    Geometry.Vertex(
                        position = Position((x - HALF) * RETICLE_SIZE, (y - HALF) * RETICLE_SIZE, 0f),
                        uvCoordinate = UvCoordinate(x.toFloat(), y.toFloat()),
                    )
                },
            ).indices(listOf(0, 1, 2, 0, 2, 3))
            .build(engine)
    val node =
        GeometryNode(
            engine = engine,
            geometry = geometry,
            materialInstance =
                materialLoader.createImageInstance(texture).apply {
                    setCullingMode(Material.CullingMode.NONE)
                    setDepthCulling(false)
                },
            destroyMaterialsOnDispose = true,
        ) {
            castShadows(false)
            receiveShadows(false)
            priority(LAST)
        }.apply { isVisible = false }

    fun show(reticle: Reticle?) {
        node.isVisible = reticle != null
        if (reticle != null) node.transform = reticle.toTransform()
    }

    fun destroy() {
        engine.safeDestroyGeometry(geometry)
        engine.safeDestroyTexture(texture)
    }
}

/** Z of the image is the normal of the surface. */
internal fun Reticle.toTransform(): Mat4 {
    val side = if (normal.y in -HALF..HALF) Vector3(0.0, 1.0, 0.0) else Vector3(0.0, 0.0, 1.0)
    val x = side.cross(normal).normalized()
    return Mat4(
        Float4(x.toPosition(), 0f),
        Float4(normal.cross(x).toPosition(), 0f),
        Float4(normal.toPosition(), 0f),
        Float4(position.toPosition(), 1f),
    )
}

private fun reticleBitmap(fits: Boolean): Bitmap =
    createBitmap(IMAGE_PIXELS, IMAGE_PIXELS).apply {
        val canvas = Canvas(this)
        val middle = IMAGE_PIXELS / 2f
        val radius = middle - CONTOUR_PIXELS
        // The contour is seen on a white floor, the line on a dark one.
        listOf(SCRIM to CONTOUR_PIXELS, ON_IMAGE to LINE_PIXELS).forEach { (color, width) ->
            val paint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = color
                    style = Paint.Style.STROKE
                    strokeWidth = width
                    strokeCap = Paint.Cap.ROUND
                }
            if (fits) {
                canvas.drawCircle(middle, middle, radius, paint)
                canvas.drawPoint(middle, middle, paint.apply { strokeWidth = width * 2 })
            } else {
                repeat(ARCS) { index ->
                    val start = (index * FULL_TURN / ARCS).toFloat()
                    canvas.drawArc(
                        middle - radius,
                        middle - radius,
                        middle + radius,
                        middle + radius,
                        start,
                        ARC_DEGREES,
                        false,
                        paint,
                    )
                }
                canvas.drawLine(middle - CROSS, middle - CROSS, middle + CROSS, middle + CROSS, paint)
                canvas.drawLine(middle - CROSS, middle + CROSS, middle + CROSS, middle - CROSS, paint)
            }
        }
    }

private fun Vector3.toPosition() = Float3(x.toFloat(), y.toFloat(), z.toFloat())

private const val TAG = "PlacementNode"
private const val PENDING_ALPHA = 0.5f
private const val HALF = 0.5f
private const val RETICLE_SIZE = 0.3f
private const val LAST = 7
private const val IMAGE_PIXELS = 256
private const val CONTOUR_PIXELS = 24f
private const val LINE_PIXELS = 12f
private const val CROSS = 36f
private const val ARCS = 4
private const val ARC_DEGREES = 50f
private const val FULL_TURN = 360

/** The brand yellow, added to the light of the selected model. */
private val SELECTED_GLOW = listOf(0.3f, 0.23f, 0.04f)
