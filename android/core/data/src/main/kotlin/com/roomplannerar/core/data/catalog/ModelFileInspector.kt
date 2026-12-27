package com.roomplannerar.core.data.catalog

import java.io.DataInputStream
import java.io.File
import java.io.IOException
import javax.inject.Inject

/**
 * Whether a downloaded file opens as a 3D model. The real check belongs to `core:ar` (`add-model-catalog` 6.1,
 * KAN-72): replace the Hilt binding of this interface with it.
 */
fun interface ModelFileInspector {
    suspend fun isReadableModel(file: File): Boolean
}

/** TEMPORARY until KAN-72: only the 12 byte GLB header (magic "glTF", version 2, the declared length). */
class GlbHeaderInspector
    @Inject
    constructor() : ModelFileInspector {
        override suspend fun isReadableModel(file: File): Boolean =
            try {
                DataInputStream(file.inputStream()).use { input ->
                    // The header is little endian.
                    val magic = Integer.reverseBytes(input.readInt())
                    val version = Integer.reverseBytes(input.readInt())
                    val length = Integer.reverseBytes(input.readInt()).toLong() and UNSIGNED
                    magic == MAGIC && version == VERSION && length == file.length()
                }
            } catch (
                @Suppress("SwallowedException") failure: IOException,
            ) {
                false
            }

        private companion object {
            const val MAGIC = 0x46546C67 // "glTF"
            const val VERSION = 2
            const val UNSIGNED = 0xFFFFFFFFL
        }
    }
