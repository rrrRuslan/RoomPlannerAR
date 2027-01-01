package com.roomplannerar.core.ar.modelfile

import org.json.JSONArray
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
        FileChannel.open(file.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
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
            val json = JSONObject(text.decodeToString())
            val materials = json.getJSONArray("materials")
            val colors =
                (0 until materials.length()).map { index ->
                    val material = materials.getJSONObject(index).put("name", "$index").put("alphaMode", "BLEND")
                    MaterialColors(
                        base =
                            material
                                .optJSONObject("pbrMetallicRoughness")
                                ?.optJSONArray("baseColorFactor")
                                .toFloats() ?: WHITE,
                        emissive = material.optJSONArray("emissiveFactor").toFloats() ?: BLACK,
                    )
                }
            // The engine compares "image/png" with the text as it is written.
            val changed = json.toString().replace("\\/", "/").encodeToByteArray()
            val padded = changed + ByteArray(-changed.size and (Int.SIZE_BYTES - 1)) { ' '.code.toByte() }
            return PlaceableGlb(padded, glb.slice(), colors)
        }

        private fun JSONArray?.toFloats() =
            this?.let { list ->
                (0 until list.length()).map {
                    list
                        .getDouble(
                            it,
                        ).toFloat()
                }
            }
    }
}
