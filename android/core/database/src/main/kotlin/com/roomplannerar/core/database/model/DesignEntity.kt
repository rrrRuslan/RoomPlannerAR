package com.roomplannerar.core.database.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Minimal saved-design row used by the gallery skeleton.
 * The full schema (restore data, preview path, scan link) is owned by the `design-persistence` change (wave 4).
 */
@Entity(tableName = "designs")
data class DesignEntity(
    @PrimaryKey val id: String,
    val name: String,
    val updatedAtEpochMillis: Long,
)
