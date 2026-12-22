package com.roomplannerar.core.data.launch

import java.io.File
import java.io.IOException

/** The single "Later" record: recommended version (normalized) and the time of the tap, UTC millis. */
interface UpdateLaterStore {
    fun read(): LaterRecord?

    /** Replaces the record. A failure is swallowed: the dialog just appears next time. */
    fun write(record: LaterRecord)
}

data class LaterRecord(
    val version: String,
    val atMillis: Long,
)

/** "Later" postpones the dialog for the same recommended version for 7 days = 168 hours (design.md, section 3). */
object LaterRule {
    const val WINDOW_MILLIS: Long = 168L * 60 * 60 * 1000

    fun isPostponed(
        record: LaterRecord?,
        recommended: AppVersion,
        nowMillis: Long,
    ): Boolean {
        if (record == null || record.version != recommended.normalized()) return false
        val elapsed = nowMillis - record.atMillis
        // A clock moved back (negative difference) shows the dialog.
        return elapsed in 0 until WINDOW_MILLIS
    }
}

class FileUpdateLaterStore(
    private val file: File,
) : UpdateLaterStore {
    override fun read(): LaterRecord? =
        try {
            val lines = file.takeIf { it.isFile }?.readLines()
            val version = lines?.getOrNull(0)
            val at = lines?.getOrNull(1)?.toLongOrNull()
            if (version != null && at != null && AppVersion.parse(version) != null) LaterRecord(version, at) else null
        } catch (
            @Suppress("SwallowedException") failure: IOException,
        ) {
            null
        }

    override fun write(record: LaterRecord) {
        try {
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, file.name + ".tmp")
            // No fsync, unlike the cache: this record is not essential. After a power loss the old or no record
            // means the dialog is shown once more, and the atomic rename keeps the file whole anyway.
            temp.writeText("${record.version}\n${record.atMillis}\n")
            if (!temp.renameTo(file)) temp.delete()
        } catch (
            @Suppress("SwallowedException") failure: IOException,
        ) {
            // The record is not essential.
        }
    }
}
