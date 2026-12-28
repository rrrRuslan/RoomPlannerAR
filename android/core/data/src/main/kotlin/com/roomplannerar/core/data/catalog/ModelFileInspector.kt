package com.roomplannerar.core.data.catalog

import java.io.File

/** What the check of a downloaded model file found. */
enum class ModelInspection {
    /** Opens as a 3D model. */
    Ready,

    /** The problem is in the file: it is not kept, and the download counts as corrupted. */
    Damaged,

    /** The phone could not check the file (memory, engine, reading): it is not kept, but it is not called damaged. */
    NotChecked,
}

/**
 * Whether a downloaded file opens as a 3D model. The check needs the 3D engine of `core:ar`, which this module does not
 * depend on: `:app` binds it. A cancelled check throws `CancellationException`.
 */
fun interface ModelFileInspector {
    suspend fun inspect(file: File): ModelInspection
}
