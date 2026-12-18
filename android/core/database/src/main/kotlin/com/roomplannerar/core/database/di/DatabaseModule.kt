package com.roomplannerar.core.database.di

import android.content.Context
import androidx.room.Room
import com.roomplannerar.core.database.RoomPlannerDatabase
import com.roomplannerar.core.database.dao.DesignDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
    ): RoomPlannerDatabase =
        Room.databaseBuilder(context, RoomPlannerDatabase::class.java, "roomplanner.db").build()

    @Provides
    fun provideDesignDao(database: RoomPlannerDatabase): DesignDao = database.designDao()
}
