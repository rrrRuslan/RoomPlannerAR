package com.roomplannerar.core.data.model

import java.time.Instant

/** Domain model of one saved item on the gallery screen (skeleton: designs only). */
data class GalleryItem(
    val id: String,
    val name: String,
    val updatedAt: Instant,
)
