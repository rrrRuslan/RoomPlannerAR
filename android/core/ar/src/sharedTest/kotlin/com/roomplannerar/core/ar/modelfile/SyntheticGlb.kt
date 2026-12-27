package com.roomplannerar.core.ar.modelfile

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream

/** A textured pyramid as the catalog converter writes it, made in code: the repository has no model files. */
internal class SyntheticGlb(
    private val texture: ByteArray = png(),
    private val mimeType: String = "image/png",
) {
    val json =
        JSONObject(
            """
            {
              "asset": {"version": "2.0"},
              "scene": 0,
              "scenes": [{"nodes": [0]}],
              "nodes": [{"mesh": 0}],
              "meshes": [{"primitives": [{
                "attributes": {"POSITION": 0, "NORMAL": 1, "TEXCOORD_0": 2}, "indices": 3, "material": 0}]}],
              "materials": [{"pbrMetallicRoughness": {"baseColorTexture": {"index": 0}}}],
              "textures": [{"source": 0}],
              "images": [{"bufferView": 4, "mimeType": "$mimeType"}],
              "accessors": [
                {"bufferView": 0, "componentType": 5126, "count": 4, "type": "VEC3", "min": [0, 0, 0], "max": [1, 1, 1]},
                {"bufferView": 1, "componentType": 5126, "count": 4, "type": "VEC3"},
                {"bufferView": 2, "componentType": 5126, "count": 4, "type": "VEC2"},
                {"bufferView": 3, "componentType": 5123, "count": 12, "type": "SCALAR"}]
            }
            """,
        )
    val binary = ByteArrayOutputStream()

    init {
        val views = JSONArray()

        fun view(bytes: ByteArray) {
            views.put(JSONObject().put("buffer", 0).put("byteOffset", binary.size()).put("byteLength", bytes.size))
            binary.write(bytes)
            while (binary.size() % 4 != 0) binary.write(0)
        }
        view(floats(0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1))
        view(floats(0, 1, 0, 0, 1, 0, 0, 1, 0, 0, 1, 0))
        view(floats(0, 0, 1, 0, 0, 1, 1, 1))
        view(shorts(0, 2, 1, 0, 1, 3, 0, 3, 2, 1, 2, 3))
        view(texture)
        json.put("bufferViews", views)
        json.put("buffers", JSONArray().put(JSONObject().put("byteLength", binary.size())))
    }

    /** The first item of a list of the document. */
    fun first(list: String): JSONObject = json.getJSONArray(list).getJSONObject(0)

    fun primitive(): JSONObject = first("meshes").getJSONArray("primitives").getJSONObject(0)

    fun bytes(json: String = this.json.toString()): ByteArray {
        val text = json.toByteArray().let { it + ByteArray(-it.size and 3) { ' '.code.toByte() } }
        val data = binary.toByteArray()
        val size = 28 + text.size + data.size
        return littleEndian(size) {
            putInt(0x46546C67).putInt(2).putInt(size)
            putInt(text.size).putInt(0x4E4F534A).put(text)
            putInt(data.size).putInt(0x004E4942).put(data)
        }
    }

    companion object {
        /** 32 x 32 pixels of noise, so that every part of the file matters. */
        fun png(): ByteArray {
            val side = 32
            val rows = ByteArrayOutputStream()
            DeflaterOutputStream(rows).use { out ->
                repeat(side) { y ->
                    out.write(0)
                    repeat(side * 3) { x -> out.write((x * 37 + y * 101) xor (x * y)) }
                }
            }
            val file = ByteArrayOutputStream()
            DataOutputStream(file).use { out ->
                out.writeLong(PNG_SIGNATURE)
                val header =
                    ByteBuffer
                        .allocate(13)
                        .putInt(side)
                        .putInt(side)
                        .put(byteArrayOf(8, 2, 0, 0, 0))
                listOf("IHDR" to header.array(), "IDAT" to rows.toByteArray(), "IEND" to byteArrayOf()).forEach {
                    val typed = it.first.toByteArray() + it.second
                    out.writeInt(it.second.size)
                    out.write(typed)
                    out.writeInt(CRC32().apply { update(typed) }.value.toInt())
                }
            }
            return file.toByteArray()
        }

        private const val PNG_SIGNATURE = -0x76AFB1B8F2F5E5F6L

        private fun floats(vararg values: Int) =
            littleEndian(values.size * 4) { values.forEach { putFloat(it.toFloat()) } }

        private fun shorts(vararg values: Int) =
            littleEndian(values.size * 2) { values.forEach { putShort(it.toShort()) } }

        private fun littleEndian(
            size: Int,
            write: ByteBuffer.() -> Unit,
        ): ByteArray =
            ByteBuffer
                .allocate(size)
                .order(ByteOrder.LITTLE_ENDIAN)
                .apply(write)
                .array()
    }
}
