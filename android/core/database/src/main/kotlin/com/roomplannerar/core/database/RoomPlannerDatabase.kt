package com.roomplannerar.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.roomplannerar.core.database.dao.DesignDao
import com.roomplannerar.core.database.model.DesignEntity

@Database(entities = [DesignEntity::class], version = 1, exportSchema = true)
abstract class RoomPlannerDatabase : RoomDatabase() {
    abstract fun designDao(): DesignDao
}
