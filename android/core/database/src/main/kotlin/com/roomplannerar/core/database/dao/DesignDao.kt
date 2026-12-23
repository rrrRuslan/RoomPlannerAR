package com.roomplannerar.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.roomplannerar.core.database.model.DesignEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DesignDao {
    @Query("SELECT * FROM designs ORDER BY updatedAtEpochMillis DESC")
    fun observeAll(): Flow<List<DesignEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(design: DesignEntity)

    @Query("DELETE FROM designs WHERE id = :id")
    suspend fun delete(id: String)
}
