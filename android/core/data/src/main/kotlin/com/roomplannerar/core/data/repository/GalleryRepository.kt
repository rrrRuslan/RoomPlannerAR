package com.roomplannerar.core.data.repository

import com.roomplannerar.core.data.model.GalleryItem
import kotlinx.coroutines.flow.Flow

interface GalleryRepository {
    /** Saved items, newest first. The flow fails if the local storage cannot be read. */
    fun observeItems(): Flow<List<GalleryItem>>
}
