package com.roomplannerar.core.ar.modelfile

import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.UbershaderProvider
import java.nio.ByteBuffer

/**
 * Opens a model with Filament's glTF loader, the one SceneView uses, but in a separate engine without a GPU
 * (`NOOP`): no GL context, no screen, and any thread, as long as one call stays on one thread.
 */
internal object FilamentModelEngine {
    /** Only for a file that has passed [GlbStructure]: on a broken one Filament ends the process. */
    fun open(glb: ByteBuffer) {
        Filament.init()
        Gltfio.init()
        // Throws IllegalStateException when the engine cannot start.
        val engine = Engine.Builder().backend(Engine.Backend.NOOP).build()
        try {
            val materials = UbershaderProvider(engine)
            val loader = AssetLoader(engine, materials, EntityManager.get())
            try {
                check(loader, glb)
            } finally {
                loader.destroy()
                materials.destroyMaterials()
                materials.destroy()
            }
        } finally {
            engine.destroy()
        }
    }

    private fun check(
        loader: AssetLoader,
        glb: ByteBuffer,
    ) {
        val asset = loader.createAsset(glb) ?: throw DamagedModelException("the engine cannot read it")
        try {
            need(asset.renderableEntities.isNotEmpty()) { "no visible mesh" }
            val size = asset.boundingBox.halfExtent
            need(size.all { it.isFinite() && it > 0 }) { "size ${size.toList()}" }
        } finally {
            loader.destroyAsset(asset)
        }
    }
}
