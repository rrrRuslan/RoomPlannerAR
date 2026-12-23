package com.roomplannerar.core.data.repository

import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.database.dao.DesignDao
import com.roomplannerar.core.database.model.DesignEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject

/** Room is the source of truth: designs live on the device only (no accounts in the first release). */
class LocalGalleryRepository
    @Inject
    constructor(
        private val designDao: DesignDao,
    ) : GalleryRepository {
        override fun observeItems(): Flow<List<GalleryItem>> =
            designDao.observeAll().map { rows -> rows.map(DesignEntity::asItem) }
    }

internal fun DesignEntity.asItem() =
    GalleryItem(
        id = id,
        kind = GalleryItemKind.Design,
        name = name,
        savedAt = Instant.ofEpochMilli(updatedAtEpochMillis),
    )
