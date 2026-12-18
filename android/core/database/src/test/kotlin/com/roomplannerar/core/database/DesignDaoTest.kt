package com.roomplannerar.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.roomplannerar.core.database.dao.DesignDao
import com.roomplannerar.core.database.model.DesignEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DesignDaoTest {
    private lateinit var database: RoomPlannerDatabase
    private lateinit var dao: DesignDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, RoomPlannerDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        dao = database.designDao()
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun gallery_contentLoading_emptyDatabaseEmitsEmptyList() =
        runTest {
            dao.observeAll().test {
                assertEquals(emptyList<DesignEntity>(), awaitItem())
            }
        }

    @Test
    fun gallery_contentLoading_designsAreOrderedNewestFirst() =
        runTest {
            dao.upsert(DesignEntity("a", "Old", updatedAtEpochMillis = 1))
            dao.upsert(DesignEntity("b", "New", updatedAtEpochMillis = 2))

            dao.observeAll().test {
                assertEquals(listOf("b", "a"), awaitItem().map { it.id })
            }
        }
}
