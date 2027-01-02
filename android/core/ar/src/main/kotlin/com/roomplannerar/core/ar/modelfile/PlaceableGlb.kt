package com.roomplannerar.core.ar.modelfile

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

/** What the AR view changes in a material of a model and has to put back. */
internal class MaterialColors(
    /** Red, green, blue, alpha. */
    val base: List<Float>,
    val emissive: List<Float>,
)

/**
 * A copy of a catalog GLB that can become translucent. The engine chooses how a material blends when it loads the
 * file, and the files are opaque. With the alpha 1 the copy looks like the original, because it writes depth.
 *
 * The materials of the copy are named "0", "1"...; [colors] are their colors in the same order.
 */
internal class PlaceableGlb private constructor(
    private val json: ByteArray,
    private val binaryChunk: ByteBuffer,
    val colors: List<MaterialColors>,
) {
    fun write(file: File) {
        val size = HEADER + CHUNK_HEADER + json.size + binaryChunk.remaining()
        val start =
            ByteBuffer
                .allocate(HEADER + CHUNK_HEADER + json.size)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putInt(MAGIC)
                .putInt(VERSION)
                .putInt(size)
                .putInt(json.size)
                .putInt(JSON_CHUNK)
                .put(json)
        start.flip()
        // A copy of the same name may be left when the system has ended the app during the loading.
        val options =
            arrayOf(StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)
        FileChannel.open(file.toPath(), *options).use { channel ->
            listOf(start, binaryChunk.duplicate()).forEach { part ->
                while (part.hasRemaining()) channel.write(part)
            }
        }
    }

    companion object {
        private const val HEADER = 12
        private const val CHUNK_HEADER = 8
        private const val MAGIC = 0x46546C67
        private const val VERSION = 2
        private const val JSON_CHUNK = 0x4E4F534A
        private val WHITE = listOf(1f, 1f, 1f, 1f)
        private val BLACK = listOf(0f, 0f, 0f)

        /** Throws `IOException` when the file cannot be read and [DamagedModelException] when it is not a model. */
        fun read(file: File): PlaceableGlb {
            val glb = mapGlb(file)
            // On a wrong structure the engine ends the process.
            GlbStructure.read(glb)
            val text = ByteArray(glb.getInt(HEADER))
            glb.position(HEADER + CHUNK_HEADER)
            glb.get(text)
            return try {
                val json = JSONObject(text.decodeToString())
                val colors = json.makeTranslucent()
                // The engine compares "image/png" with the text as it is written.
                val changed = json.toString().replace("\\/", "/").encodeToByteArray()
                val padded = changed + ByteArray(-changed.size and (Int.SIZE_BYTES - 1)) { ' '.code.toByte() }
                PlaceableGlb(padded, glb.slice(), colors)
            } catch (error: JSONException) {
                throw DamagedModelException("material", error)
            }
        }

        private fun JSONObject.makeTranslucent(): List<MaterialColors> {
            val materials = optJSONArray("materials") ?: JSONArray().also { put("materials", it) }
            addDefaultMaterial(materials)
            return materials.objects().mapIndexed { index, material ->
                material.put("name", "$index").put("alphaMode", "BLEND")
                MaterialColors(
                    base = material.optJSONObject("pbrMetallicRoughness").color("baseColorFactor", WHITE),
                    emissive = material.color("emissiveFactor", BLACK),
                )
            }
        }

        /** The engine has its own opaque material for the primitives without one; an empty one looks the same. */
        private fun JSONObject.addDefaultMaterial(materials: JSONArray) {
            val bare =
                getJSONArray("meshes")
                    .objects()
                    .flatMap { it.getJSONArray("primitives").objects() }
                    .filter { !it.has("material") }
            if (bare.isEmpty()) return
            bare.forEach { it.put("material", materials.length()) }
            materials.put(JSONObject())
        }

        private fun JSONObject?.color(
            name: String,
            byDefault: List<Float>,
        ): List<Float> {
            if (this == null || !has(name)) return byDefault
            val list = getJSONArray(name)
            need(list.length() == byDefault.size) { name }
            return byDefault.indices.map { list.getDouble(it).toFloat() }
        }

        private fun JSONArray.objects() = (0 until length()).map(::getJSONObject)
    }
}
