package com.roomplannerar.core.data.gallery

import com.roomplannerar.core.data.model.GalleryItem

/**
 * Items whose name contains [query], ignoring case. The comparison does not use the device locale
 * (so a Turkish device still finds "KITCHEN" by "kitchen"). An empty query matches everything.
 */
fun searchByName(
    items: List<GalleryItem>,
    query: String,
): List<GalleryItem> = items.filter { it.name.contains(query, ignoreCase = true) }
