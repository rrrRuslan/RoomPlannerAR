package com.roomplannerar.core.data.launch

import com.roomplannerar.core.network.launch.LaunchPart
import com.roomplannerar.core.network.launch.MAX_BODY_BYTES
import com.roomplannerar.core.network.launch.sanitizeEtag
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/** A stored document: [body] byte for byte as received, [etag] as sent by the server (null when none). */
class CachedPart(
    val body: ByteArray,
    val etag: String?,
)

/** Persistent copies of the five launch documents (design.md, section 1). */
interface LaunchCacheStore {
    /** The copy that passes every check, or null (missing, unreadable, other origin, unknown format, invalid). */
    fun read(part: LaunchPart): CachedPart?

    /** Replaces the copy atomically; false when writing failed or the body is over the limit (the old copy stays). */
    fun write(
        part: LaunchPart,
        etag: String?,
        body: ByteArray,
        savedAtMillis: Long,
    ): Boolean

    /** Removes leftovers of interrupted writes. Called at a cold start. */
    fun cleanTemporaryFiles()
}

/**
 * One file per part in a private directory outside the system cache dir. The file holds the format version, origin,
 * ETag, save time and body, so body and ETag can never disagree.
 */
class FileLaunchCacheStore(
    private val directory: File,
    private val origin: String,
) : LaunchCacheStore {
    // Writes of one store are serialized here: two writes of the same part would otherwise share one temp file.
    private val writeLock = Any()

    private fun fileOf(part: LaunchPart) = File(directory, "${part.name.lowercase()}.part")

    @Suppress("ReturnCount")
    override fun read(part: LaunchPart): CachedPart? {
        val file = fileOf(part)
        if (!file.isFile || file.length() > MAX_BODY_BYTES + HEADER_LIMIT) return null
        val record =
            try {
                DataInputStream(file.inputStream().buffered()).use { readRecord(it) }
            } catch (
                @Suppress("SwallowedException") failure: IOException,
            ) {
                null
            } ?: return null
        return record.takeIf { LaunchDocumentValidator.isValid(part, it.body) }
    }

    @Suppress("ReturnCount")
    private fun readRecord(input: DataInputStream): CachedPart? {
        if (input.readInt() != FORMAT_VERSION) return null
        if (input.readUTF() != origin) return null
        val etag = if (input.readBoolean()) input.readUTF() else null
        input.readLong() // savedAt: diagnostics only
        val size = input.readInt()
        if (size < 0 || size > MAX_BODY_BYTES) return null
        val body = ByteArray(size)
        input.readFully(body)
        if (input.read() != -1) return null
        return CachedPart(body, sanitizeEtag(etag))
    }

    override fun write(
        part: LaunchPart,
        etag: String?,
        body: ByteArray,
        savedAtMillis: Long,
    ): Boolean =
        synchronized(writeLock) { writeLocked(part, etag, body, savedAtMillis) }

    private fun writeLocked(
        part: LaunchPart,
        etag: String?,
        body: ByteArray,
        savedAtMillis: Long,
    ): Boolean =
        // A copy the reader would refuse is not written: the previous copy stays.
        body.size <= MAX_BODY_BYTES &&
            try {
                val safeEtag = sanitizeEtag(etag)
                directory.mkdirs()
                val bytes = ByteArrayOutputStream(body.size + HEADER_LIMIT)
                DataOutputStream(bytes).use { out ->
                    out.writeInt(FORMAT_VERSION)
                    out.writeUTF(origin)
                    out.writeBoolean(safeEtag != null)
                    if (safeEtag != null) out.writeUTF(safeEtag)
                    out.writeLong(savedAtMillis)
                    out.writeInt(body.size)
                    out.write(body)
                }
                val temp = File(directory, "${part.name.lowercase()}$TEMP_SUFFIX")
                temp.outputStream().use { stream ->
                    stream.write(bytes.toByteArray())
                    stream.fd.sync()
                }
                if (!temp.renameTo(fileOf(part))) {
                    temp.delete()
                    false
                } else {
                    true
                }
            } catch (
                @Suppress("SwallowedException") failure: IOException,
            ) {
                false
            }

    override fun cleanTemporaryFiles() {
        synchronized(writeLock) {
            directory.listFiles { file -> file.name.endsWith(TEMP_SUFFIX) }?.forEach { it.delete() }
        }
    }

    private companion object {
        const val FORMAT_VERSION = 1
        const val TEMP_SUFFIX = ".tmp"
        const val HEADER_LIMIT = 1024
    }
}
