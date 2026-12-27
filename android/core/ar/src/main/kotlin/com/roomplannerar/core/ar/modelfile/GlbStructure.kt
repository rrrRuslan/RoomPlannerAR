package com.roomplannerar.core.ar.modelfile

import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * What the engine does not check before it reads: lengths, offsets and indices. It covers the GLB of the catalog
 * (`contracts/catalog/README.md`): one embedded buffer, triangles, embedded textures. What the catalog never has
 * (skins, animations, morph targets, sparse accessors, required extensions) is damage, not a case to support.
 * The indices of materials, textures and samplers the engine checks itself.
 */
internal class GlbStructure private constructor(
    private val json: JSONObject,
    private val binary: ByteBuffer,
    ensureActive: () -> Unit,
) {
    private val views = json.children("bufferViews").map(::view)
    private val accessors = json.children("accessors").map(::accessor)
    private val largestIndices = mutableMapOf<Accessor, Long>()
    private val checkedPositions = mutableSetOf<Accessor>()

    /** The embedded JPEG and PNG files. */
    val images: List<ByteBuffer> =
        json.children("images").map { image ->
            need(!image.has("uri")) { "external texture" }
            need(image.text("mimeType") in ModelTextures.FORMATS) { "texture type" }
            val view = views.item(image.index("bufferView"), "image")
            binary.part(view.offset, view.length)
        }

    init {
        FORBIDDEN.forEach { need(!json.has(it)) { it } }
        json.children("textures").forEach { images.item(it.index("source"), "texture") }
        json.children("materials").forEach(::checkTextureSets)
        val meshes = json.children("meshes").map { it.children("primitives") }
        meshes.forEach { primitives ->
            ensureActive()
            primitives.forEach(::checkPrimitive)
        }
        need(visibleMeshes().any { meshes.item(it, "mesh").isNotEmpty() }) { "no visible mesh" }
    }

    /** [stride] is 0 when the elements are next to each other. */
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
        val bounds: List<List<Double>>,
    )

    private fun view(json: JSONObject): View {
        need(json.whole("buffer") == 0L) { "buffer of a view" }
        need(!json.has("extensions")) { "compressed view" }
        val offset = json.whole("byteOffset", 0)
        val length = json.whole("byteLength")
        need(length > 0 && length <= binary.limit() && offset <= binary.limit() - length) { "view range" }
        val stride = json.whole("byteStride", 0)
        need(stride == 0L || stride in STRIDES) { "stride" }
        return View(offset, length, stride.toInt())
    }

    /** The numbers may be as large as a Long: subtract from what is known to be small, never add to them. */
    private fun accessor(json: JSONObject): Accessor {
        need(!json.has("sparse")) { "sparse accessor" }
        val view = views.item(json.index("bufferView"), "accessor")
        val component = json.index("componentType")
        val type = json.text("type")
        val componentSize = COMPONENT_SIZES[component]
        val components = COMPONENTS[type]
        if (componentSize == null || components == null) throw DamagedModelException("accessor type")
        val size = componentSize * components
        val stride = if (view.stride == 0) size else view.stride
        val offset = json.whole("byteOffset", 0)
        val count = json.whole("count")
        need(stride >= size && offset <= view.length - size) { "accessor range" }
        need(count > 0 && count - 1 <= (view.length - size - offset) / stride) { "accessor count" }
        val start = view.offset + offset
        need(stride % componentSize == 0 && start % componentSize == 0L) { "accessor alignment" }
        return Accessor(start, count.toInt(), stride, component, type, BOUNDS.map(json::numbers))
    }

    /** There is only TEXCOORD_0. A texture that wants another one ends the process in the engine. */
    private fun checkTextureSets(part: JSONObject) {
        need(part.whole("texCoord", 0) == 0L) { "texCoord" }
        part.keys().forEach { name -> (part.opt(name) as? JSONObject)?.let(::checkTextureSets) }
    }

    private fun checkPrimitive(json: JSONObject) {
        need(json.whole("mode", TRIANGLES) == TRIANGLES) { "not triangles" }
        need(!json.has("targets") && !json.has("extensions")) { "unsupported primitive" }
        val names = json.child("attributes")
        // The engine ends the process on many wrong types, so only what the converter writes is allowed.
        need(names.length() == ATTRIBUTES.size) { "attributes" }
        val attributes =
            ATTRIBUTES.map { (name, type) ->
                val accessor = accessors.item(names.index(name), name)
                need(accessor.type == type && accessor.component == FLOAT) { "$name type" }
                accessor
            }
        val position = attributes.first()
        need(attributes.all { it.count == position.count }) { "attribute count" }
        if (checkedPositions.add(position)) checkNumbers(position)
        if (json.has("indices")) {
            val indices = accessors.item(json.index("indices"), "indices")
            need(largestIndices.getOrPut(indices) { largestIndex(indices) } < position.count) { "index out of range" }
        }
    }

    /** The engine takes the size of the model from the declared bounds, so they have to be there. */
    private fun checkNumbers(position: Accessor) {
        position.bounds.forEach { bound ->
            need(bound.size == AXES && bound.all { it.toFloat().isFinite() }) { "bounds" }
        }
        for (vertex in 0 until position.count) {
            val at = position.at(vertex)
            need((0 until AXES).all { binary.getFloat(at + it * Float.SIZE_BYTES).isFinite() }) { "position" }
        }
    }

    private fun largestIndex(indices: Accessor): Long {
        need(indices.type == "SCALAR" && indices.count % AXES == 0) { "indices" }
        // The engine reads indices one after another, whatever the stride.
        need(indices.stride == COMPONENT_SIZES[indices.component]) { "stride of indices" }
        val read: (Int) -> Long =
            when (indices.component) {
                UNSIGNED_BYTE -> { at -> binary.get(at).toLong() and BYTE_MASK }
                UNSIGNED_SHORT -> { at -> binary.getShort(at).toLong() and SHORT_MASK }
                UNSIGNED_INT -> { at -> binary.getInt(at).toLong() and INT_MASK }
                else -> throw DamagedModelException("index type")
            }
        return (0 until indices.count).maxOf { read(indices.at(it)) }
    }

    private fun Accessor.at(index: Int) = (offset + stride.toLong() * index).toInt()

    /** Meshes that the nodes of the scenes show. A node met twice is a loop or a shared child, both invalid. */
    private fun visibleMeshes(): List<Int> {
        val nodes = json.children("nodes")
        val seen = mutableSetOf<Int>()
        val waiting = ArrayDeque<Int>()
        json.children("scenes").forEach { waiting += it.indices("nodes") }
        val meshes = mutableListOf<Int>()
        while (waiting.isNotEmpty()) {
            val index = waiting.removeFirst()
            val node = nodes.item(index, "node")
            need(seen.add(index)) { "node loop" }
            waiting += node.indices("children")
            if (node.has("mesh")) meshes += node.index("mesh")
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

        private const val TRIANGLES = 4L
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
        private val ATTRIBUTES = listOf("POSITION" to "VEC3", "NORMAL" to "VEC3", "TEXCOORD_0" to "VEC2")
        private val COMPONENTS = mapOf("SCALAR" to 1, "VEC2" to 2, "VEC3" to 3, "VEC4" to 4)

        /** By the specification; the engine keeps a stride in one byte. */
        private val STRIDES = 4L..252L
        private val BOUNDS = listOf("min", "max")
        private val FORBIDDEN = listOf("extensionsRequired", "skins", "animations")

        /**
         * Throws [DamagedModelException] when [glb] (little endian) is not a complete GLB of the catalog.
         * [ensureActive] is called before every mesh, the only long part.
         */
        fun read(
            glb: ByteBuffer,
            ensureActive: () -> Unit = {},
        ): GlbStructure {
            need(glb.limit() >= HEADER + CHUNK_HEADER && glb.getInt(0) == MAGIC) { "not a GLB" }
            need(glb.getInt(Int.SIZE_BYTES) == VERSION) { "version" }
            need(glb.getInt(2 * Int.SIZE_BYTES) == glb.limit()) { "length" }
            val text = glb.chunk(HEADER, JSON_CHUNK)
            val binary = glb.chunk(HEADER + CHUNK_HEADER + text.limit(), BINARY_CHUNK)
            val json = strictJson(Charsets.UTF_8.decode(text).toString())
            val buffers = json.children("buffers")
            need(buffers.size == 1 && !buffers[0].has("uri")) { "buffers" }
            val length = buffers[0].whole("byteLength")
            need(length in 1..binary.limit()) { "buffer length" }
            return GlbStructure(json, binary.part(0, length), ensureActive)
        }

        private fun ByteBuffer.chunk(
            at: Int,
            kind: Int,
        ): ByteBuffer {
            need(at <= limit() - CHUNK_HEADER && getInt(at + Int.SIZE_BYTES) == kind) { "chunk" }
            val length = getInt(at)
            need(
                length >= 0 && length % Int.SIZE_BYTES == 0 && length <= limit() - CHUNK_HEADER - at,
            ) { "chunk length" }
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
    }
}
