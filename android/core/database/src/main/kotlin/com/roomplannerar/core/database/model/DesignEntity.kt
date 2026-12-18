package com.roomplannerar.core.database.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Minimal saved-design row used by the gallery skeleton.
 * TEMPORARY schema version 1: replaced by `design-persistence` (a destructive migration is acceptable before
 * the first release). The full schema (restore data, preview path, scan link) belongs to that change (wave 4).
 */
@Entity(tableName = "designs")
data class DesignEntity(
    @PrimaryKey val id: String,
    val name: String,
    val updatedAtEpochMillis: Long,
)
