package com.roomplannerar.core.data.repository

import android.database.sqlite.SQLiteException
import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.database.dao.DesignDao
import com.roomplannerar.core.database.model.DesignEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject

/**
 * Room is the source of truth: designs live on the device only (no accounts in the first release).
 * Scans have no storage until `room-scan`, and designs have no preview files until `design-persistence`.
 */
class LocalGalleryRepository
    @Inject
    constructor(
        private val designDao: DesignDao,
    ) : GalleryRepository {
        override fun observeItems(kind: GalleryItemKind): Flow<List<GalleryItem>> =
            when (kind) {
                GalleryItemKind.Design -> designDao.observeAll().map { rows -> rows.map(DesignEntity::asItem) }
                GalleryItemKind.Scan -> flowOf(emptyList())
            }

        override suspend fun delete(ids: Set<String>): Set<String> = ids.filterNot { removeDesign(it) }.toSet()

        private suspend fun removeDesign(id: String): Boolean =
            try {
                designDao.delete(id)
                true
            } catch (_: SQLiteException) {
                false
            }
    }

internal fun DesignEntity.asItem() =
    GalleryItem(
        id = id,
        kind = GalleryItemKind.Design,
        name = name,
        savedAt = Instant.ofEpochMilli(updatedAtEpochMillis),
    )
