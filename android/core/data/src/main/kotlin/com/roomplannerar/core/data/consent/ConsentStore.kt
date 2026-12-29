package com.roomplannerar.core.data.consent

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** The answer to the consent request (ADR-013, section 2). */
enum class ConsentDecision {
    Granted,
    Denied,

    /** No answer on this device, also when the saved one cannot be read. Collection is off. */
    Unanswered,
}

/** What is stored: the decision and the mark that what the SDKs hold still has to be deleted. */
data class ConsentRecord(
    val decision: ConsentDecision = ConsentDecision.Unanswered,
    val cleanupPending: Boolean = false,
)

interface ConsentStore {
    fun read(): ConsentRecord

    /** False when the record was not saved; the saved one then stays as it was. */
    fun write(record: ConsentRecord): Boolean
}

/**
 * One small file, replaced by a rename, so that a half written record is never read. Keep it in `noBackupFilesDir`:
 * the answer belongs to this installation and moves neither to a backup nor to another device.
 */
class FileConsentStore(
    private val file: File,
) : ConsentStore {
    override fun read(): ConsentRecord {
        val lines =
            try {
                file.readLines()
            } catch (
                @Suppress("SwallowedException") failure: IOException,
            ) {
                emptyList()
            }
        val decision =
            when (lines.firstOrNull()) {
                GRANTED -> ConsentDecision.Granted
                DENIED -> ConsentDecision.Denied
                else -> ConsentDecision.Unanswered
            }
        val cleanup = decision != ConsentDecision.Unanswered && lines.getOrNull(1) == CLEANUP
        return ConsentRecord(decision, cleanup)
    }

    override fun write(record: ConsentRecord): Boolean {
        require(record.decision != ConsentDecision.Unanswered) { "An answer is saved, never its absence" }
        val decision = if (record.decision == ConsentDecision.Granted) GRANTED else DENIED
        val text = if (record.cleanupPending) "$decision\n$CLEANUP\n" else "$decision\n"
        val temporary = File(file.parentFile, "${file.name}.tmp")
        return try {
            file.parentFile?.mkdirs()
            FileOutputStream(temporary).use {
                it.write(text.toByteArray())
                it.fd.sync()
            }
            temporary.renameTo(file)
        } catch (
            @Suppress("SwallowedException") failure: IOException,
        ) {
            false
        }
    }

    private companion object {
        const val GRANTED = "granted"
        const val DENIED = "denied"
        const val CLEANUP = "cleanup"
    }
}
