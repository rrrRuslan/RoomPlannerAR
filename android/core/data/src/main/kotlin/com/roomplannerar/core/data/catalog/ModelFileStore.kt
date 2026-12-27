package com.roomplannerar.core.data.catalog

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** A verified file on the device. */
data class StoredModel(
    val version: Long,
    val file: File,
)

/**
 * The verified model files: one per model id and version, never by the file name of the URL. Keep [directory] in
 * `noBackupFilesDir`: it is private, not backed up and not cleared by the system as a cache. There is no size limit
 * and nothing is removed, except older versions of a model that got a newer one.
 */
class ModelFileStore(
    private val directory: File,
) {
    private var cleaned = false

    /** Newest stored version of every model; a removed file is simply not listed. */
    fun all(): Map<String, StoredModel> {
        cleanOnce()
        return directory
            .listFiles()
            .orEmpty()
            .mapNotNull { file ->
                val match = FILE_NAME.matchEntire(file.name) ?: return@mapNotNull null
                val version = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
                match.groupValues[1] to StoredModel(version, file)
            }.sortedBy { it.second.version }
            .toMap() // the last, newest, entry of an id wins
    }

    fun find(modelId: String): StoredModel? = all()[modelId]

    /** A new empty temporary file for one download. */
    fun newTemporary(): File {
        cleanOnce()
        directory.mkdirs()
        return File.createTempFile("model-", TEMP_SUFFIX, directory)
    }

    /** Bytes the device can still give to this directory. */
    fun freeSpace(): Long {
        directory.mkdirs()
        return directory.usableSpace
    }

    /** Publishes a verified [temporary] file atomically and drops the older versions of the model. */
    fun commit(
        temporary: File,
        modelId: String,
        version: Long,
    ): File {
        val target = File(directory, "$modelId-v$version$SUFFIX")
        Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        directory
            .listFiles()
            .orEmpty()
            .filter { file ->
                val match = FILE_NAME.matchEntire(file.name)
                match != null && match.groupValues[1] == modelId && file.name != target.name
            }.forEach { it.delete() }
        return target
    }

    /** Leftovers of a killed process. Runs before this process creates its first temporary file. */
    @Synchronized
    private fun cleanOnce() {
        if (cleaned) return
        cleaned = true
        directory.listFiles { file -> file.name.endsWith(TEMP_SUFFIX) }?.forEach { it.delete() }
    }

    private companion object {
        const val SUFFIX = ".glb"
        const val TEMP_SUFFIX = ".tmp"
        val FILE_NAME = Regex("^(.+)-v(\\d+)\\.glb$")
    }
}
