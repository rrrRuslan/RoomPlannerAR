package com.roomplannerar.core.data.repository

import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.model.GalleryItemKind
import kotlinx.coroutines.flow.Flow

interface GalleryRepository {
    /**
     * Saved items of one kind, newest first. Every new collection reads the storage again (refresh and retry);
     * the flow fails if the storage cannot be read.
     */
    fun observeItems(kind: GalleryItemKind): Flow<List<GalleryItem>>

    /** Removes all data of the items. Returns the ids that could not be removed: those items stay. */
    suspend fun delete(ids: Set<String>): Set<String>
}
