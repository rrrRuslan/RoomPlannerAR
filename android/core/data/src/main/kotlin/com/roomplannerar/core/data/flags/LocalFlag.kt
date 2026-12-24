package com.roomplannerar.core.data.flags

import java.io.File
import java.io.IOException

/** A yes/no mark of this installation. */
interface LocalFlag {
    fun isSet(): Boolean

    /** A failure is swallowed: the mark then reads as before. */
    fun set(value: Boolean)
}

/** The mark is the existence of [marker]. Keep it in `noBackupFilesDir`: it must not move to another device. */
class FileFlag(
    private val marker: File,
) : LocalFlag {
    override fun isSet(): Boolean = marker.isFile

    override fun set(value: Boolean) {
        try {
            if (value) {
                marker.parentFile?.mkdirs()
                marker.createNewFile()
            } else {
                marker.delete()
            }
        } catch (
            @Suppress("SwallowedException") failure: IOException,
        ) {
            // Not essential: see the callers.
        }
    }
}
