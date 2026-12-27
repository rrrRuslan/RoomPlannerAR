package com.roomplannerar.core.data.catalog

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap

/** A verified file on the device. */
data class StoredModel(
    val version: Long,
    val file: File,
)

/**
 * The verified model files: one per model id and version, never by the file name of the URL. Keep [directory] in
 * `noBackupFilesDir`: it is private, not backed up and not cleared by the system as a cache. There is no size limit
 * and nothing is removed, except older versions of a model that got a newer one.
 *
 * An index in memory answers [cached] without touching the disk. Everything else does disk work: call it off the main
 * thread.
 */
class ModelFileStore(
    private val directory: File,
    private val usableSpace: (File) -> Long = File::getUsableSpace,
) {
    private val index = ConcurrentHashMap<String, StoredModel>()
    private var loaded = false

    /** What the index says, without looking at the disk. */
    fun cached(modelId: String): StoredModel? = index[modelId]

    /** The stored version of the model if its file is still there; a removed file leaves the index. */
    fun find(modelId: String): StoredModel? {
        load()
        return index.computeIfPresent(modelId) { _, stored -> stored.takeIf { it.file.isFile } }
    }

    /** Every model whose file is still there. */
    fun all(): Map<String, StoredModel> {
        load()
        index.keys.forEach(::find)
        return HashMap(index)
    }

    /** A new empty temporary file for one download. */
    fun newTemporary(): File {
        load()
        directory.mkdirs()
        return File.createTempFile("model-", TEMP_SUFFIX, directory)
    }

    /** Bytes the device can still give to this directory. */
    fun freeSpace(): Long {
        directory.mkdirs()
        return usableSpace(directory)
    }

    /**
     * Publishes a verified [temporary] file atomically. The second value is the file of the replaced version, which
     * the caller deletes.
     */
    fun commit(
        temporary: File,
        modelId: String,
        version: Long,
    ): Pair<StoredModel, File?> {
        val target = File(directory, "$modelId-v$version$SUFFIX")
        Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        val stored = StoredModel(version, target)
        val replaced = index.put(modelId, stored)?.file
        return stored to replaced?.takeIf { it != target }
    }

    /** Once per process, before the first temporary file: removes what a killed process left and reads the index. */
    @Synchronized
    private fun load() {
        if (loaded) return
        loaded = true
        directory
            .listFiles()
            .orEmpty()
            .forEach { file ->
                val match = FILE_NAME.matchEntire(file.name)
                val version = match?.groupValues?.get(2)?.toLongOrNull()
                if (file.name.endsWith(TEMP_SUFFIX)) file.delete()
                if (match == null || version == null) return@forEach
                val id = match.groupValues[1]
                val other = index[id]
                // Two versions: the process was killed before the older one was deleted.
                if (other == null || other.version < version) {
                    index[id] = StoredModel(version, file)
                    other?.file?.delete()
                } else {
                    file.delete()
                }
            }
    }

    private companion object {
        const val SUFFIX = ".glb"
        const val TEMP_SUFFIX = ".tmp"
        val FILE_NAME = Regex("^(.+)-v(\\d+)\\.glb$")
    }
}
