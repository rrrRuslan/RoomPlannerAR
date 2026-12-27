package com.roomplannerar.core.ar.modelfile

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * What the engine does not check before it reads: lengths, offsets and indices. It covers the GLB of the catalog
 * (`contracts/catalog/README.md`): one embedded buffer, triangles, embedded textures. What the catalog never has
 * (skins, animations, morph targets, sparse accessors, required extensions) is damage, not a case to support.
 */
internal class GlbStructure private constructor(
    private val json: JSONObject,
    private val binary: ByteBuffer,
) {
    private val views = json.objects("bufferViews").map(::view)
    private val accessors = json.objects("accessors")

    /** The embedded JPEG and PNG files. */
    val images: List<ByteBuffer> =
        json.objects("images").map { image ->
            need(!image.has("uri")) { "external texture" }
            val view = views.item(image.getInt("bufferView"), "image")
            binary.part(view.offset, view.length)
        }

    init {
        FORBIDDEN.forEach { need(json.isNull(it)) { it } }
        json.objects("textures").forEach { images.item(it.getInt("source"), "texture") }
        val meshes = json.objects("meshes")
        meshes.forEach { mesh -> mesh.objects("primitives").forEach(::checkPrimitive) }
        need(visibleMeshes().any { meshes.item(it, "mesh").objects("primitives").isNotEmpty() }) { "no visible mesh" }
    }

    private class View(
        val offset: Long,
        val length: Long,
        val stride: Int,
    )

    /** [stride] is the distance between two elements, [offset] is from the start of the binary part. */
    private class Accessor(
        val offset: Long,
        val count: Int,
        val stride: Int,
        val component: Int,
        val type: String,
    )

    private fun view(json: JSONObject): View {
        need(json.getInt("buffer") == 0) { "buffer of a view" }
        need(json.isNull("extensions")) { "compressed view" }
        val view = View(json.optLong("byteOffset"), json.getLong("byteLength"), json.optInt("byteStride"))
        need(view.offset >= 0 && view.length > 0 && view.offset <= binary.limit() - view.length) { "view range" }
        return view
    }

    private fun accessor(index: Int): Accessor {
        val json = accessors.item(index, "accessor")
        need(json.isNull("sparse")) { "sparse accessor" }
        val view = views.item(json.getInt("bufferView"), "accessor")
        val component = json.getInt("componentType")
        val type = json.getString("type")
        val componentSize = COMPONENT_SIZES[component]
        val components = COMPONENTS[type]
        if (componentSize == null || components == null) throw DamagedModelException("accessor type")
        val size = componentSize * components
        val stride = if (view.stride == 0) size else view.stride
        val offset = json.optLong("byteOffset")
        val count = json.getLong("count")
        need(stride >= size && stride % componentSize == 0 && (view.offset + offset) % componentSize == 0L) {
            "accessor alignment"
        }
        need(offset >= 0 && count in 1..view.length && offset + stride * (count - 1) + size <= view.length) {
            "accessor range"
        }
        return Accessor(view.offset + offset, count.toInt(), stride, component, type)
    }

    private fun checkPrimitive(json: JSONObject) {
        need(json.optInt("mode", TRIANGLES) == TRIANGLES) { "not triangles" }
        need(json.isNull("targets") && json.isNull("extensions")) { "unsupported primitive" }
        val attributes = json.getJSONObject("attributes")
        val positionIndex = attributes.getInt("POSITION")
        val position = accessor(positionIndex)
        need(position.type == "VEC3" && position.component == FLOAT) { "position type" }
        attributes.keys().forEach { need(accessor(attributes.getInt(it)).count == position.count) { "$it count" } }
        checkNumbers(position, accessors[positionIndex])
        if (json.has("indices")) checkIndices(accessor(json.getInt("indices")), position.count)
    }

    /** The engine takes the size of the model from the declared bounds, so they have to be there. */
    private fun checkNumbers(
        position: Accessor,
        json: JSONObject,
    ) {
        BOUNDS.forEach { name ->
            val bound = json.getJSONArray(name)
            need(bound.length() == AXES && (0 until AXES).all { bound.getDouble(it).toFloat().isFinite() }) { name }
        }
        for (vertex in 0 until position.count) {
            val at = position.at(vertex)
            need((0 until AXES).all { binary.getFloat(at + it * Float.SIZE_BYTES).isFinite() }) { "position" }
        }
    }

    private fun checkIndices(
        indices: Accessor,
        vertices: Int,
    ) {
        need(indices.type == "SCALAR" && indices.count % AXES == 0) { "indices" }
        val read: (Int) -> Long =
            when (indices.component) {
                UNSIGNED_BYTE -> { at -> binary.get(at).toLong() and BYTE_MASK }
                UNSIGNED_SHORT -> { at -> binary.getShort(at).toLong() and SHORT_MASK }
                UNSIGNED_INT -> { at -> binary.getInt(at).toLong() and INT_MASK }
                else -> throw DamagedModelException("index type")
            }
        for (index in 0 until indices.count) need(read(indices.at(index)) < vertices) { "index out of range" }
    }

    private fun Accessor.at(index: Int) = (offset + stride.toLong() * index).toInt()

    /** Meshes that the nodes of the scenes show. A node met twice is a loop or a shared child, both invalid. */
    private fun visibleMeshes(): List<Int> {
        val nodes = json.objects("nodes")
        val seen = mutableSetOf<Int>()
        val waiting = ArrayDeque<Int>()
        json.objects("scenes").forEach { scene -> waiting += scene.integers("nodes") }
        val meshes = mutableListOf<Int>()
        while (waiting.isNotEmpty()) {
            val index = waiting.removeFirst()
            val node = nodes.item(index, "node")
            need(seen.add(index)) { "node loop" }
            waiting += node.integers("children")
            if (node.has("mesh")) meshes += node.getInt("mesh")
        }
        return meshes
    }

    companion object {
        private const val MAGIC = 0x46546C67 // "glTF"
        private const val JSON_CHUNK = 0x4E4F534A // "JSON"
        private const val BINARY_CHUNK = 0x004E4942 // "BIN"
        private const val VERSION = 2
        private const val HEADER = 12
        private const val CHUNK_HEADER = 8

        private const val TRIANGLES = 4
        private const val AXES = 3
        private const val UNSIGNED_BYTE = 5121
        private const val UNSIGNED_SHORT = 5123
        private const val UNSIGNED_INT = 5125
        private const val FLOAT = 5126
        private const val BYTE_MASK = 0xFFL
        private const val SHORT_MASK = 0xFFFFL
        private const val INT_MASK = 0xFFFFFFFFL
        private val COMPONENT_SIZES =
            mapOf(5120 to 1, UNSIGNED_BYTE to 1, 5122 to 2, UNSIGNED_SHORT to 2, UNSIGNED_INT to 4, FLOAT to 4)
        private val COMPONENTS = mapOf("SCALAR" to 1, "VEC2" to 2, "VEC3" to 3, "VEC4" to 4)
        private val BOUNDS = listOf("min", "max")
        private val FORBIDDEN = listOf("extensionsRequired", "skins", "animations")

        /** Throws [DamagedModelException] when [glb] (little endian) is not a complete GLB of the catalog. */
        fun read(glb: ByteBuffer): GlbStructure {
            need(glb.limit() >= HEADER + CHUNK_HEADER && glb.getInt(0) == MAGIC) { "not a GLB" }
            need(glb.getInt(Int.SIZE_BYTES) == VERSION) { "version" }
            need(glb.getInt(2 * Int.SIZE_BYTES) == glb.limit()) { "length" }
            val text = glb.chunk(HEADER, JSON_CHUNK)
            val binary = glb.chunk(HEADER + CHUNK_HEADER + text.limit(), BINARY_CHUNK)
            return try {
                val json = JSONObject(Charsets.UTF_8.decode(text).toString())
                val buffers = json.objects("buffers")
                need(buffers.size == 1 && !buffers[0].has("uri")) { "buffers" }
                val length = buffers[0].getLong("byteLength")
                need(length in 1..binary.limit()) { "buffer length" }
                GlbStructure(json, binary.part(0, length))
            } catch (failure: JSONException) {
                throw DamagedModelException("JSON", failure)
            }
        }

        private fun ByteBuffer.chunk(
            at: Int,
            kind: Int,
        ): ByteBuffer {
            need(at <= limit() - CHUNK_HEADER && getInt(at + Int.SIZE_BYTES) == kind) { "chunk" }
            val length = getInt(at)
            need(length >= 0 && length <= limit() - CHUNK_HEADER - at) { "chunk length" }
            return part(at + CHUNK_HEADER.toLong(), length.toLong())
        }

        private fun ByteBuffer.part(
            offset: Long,
            length: Long,
        ): ByteBuffer {
            val copy = duplicate()
            copy.limit((offset + length).toInt()).position(offset.toInt())
            return copy.slice().order(ByteOrder.LITTLE_ENDIAN)
        }

        private fun <T> List<T>.item(
            index: Int,
            user: String,
        ): T = getOrNull(index) ?: throw DamagedModelException("$user points nowhere")

        private fun JSONObject.objects(name: String): List<JSONObject> = array(name) { getJSONObject(it) }

        private fun JSONObject.integers(name: String): List<Int> = array(name) { getInt(it) }

        private fun <T> JSONObject.array(
            name: String,
            item: JSONArray.(Int) -> T,
        ): List<T> =
            if (has(name)) {
                getJSONArray(name).let { array ->
                    List(array.length()) { array.item(it) }
                }
            } else {
                listOf()
            }
    }
}
