package com.roomplannerar.core.data.model

import java.time.Instant

enum class GalleryItemKind { Design, Scan }

/** Domain model of one saved item on the gallery screen. [previewPath] is null when the item has no preview. */
data class GalleryItem(
    val id: String,
    val kind: GalleryItemKind,
    val name: String,
    val savedAt: Instant,
    val previewPath: String? = null,
)
