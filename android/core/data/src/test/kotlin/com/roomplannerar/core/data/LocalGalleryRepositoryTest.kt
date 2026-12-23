package com.roomplannerar.core.data

import android.database.sqlite.SQLiteException
import app.cash.turbine.test
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.data.repository.LocalGalleryRepository
import com.roomplannerar.core.database.dao.DesignDao
import com.roomplannerar.core.database.model.DesignEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class LocalGalleryRepositoryTest {
    private val dao = mockk<DesignDao>()

    @Test
    fun gallery_contentLoading_mapsRowsToDomainItems() =
        runTest {
            every { dao.observeAll() } returns flowOf(listOf(DesignEntity("1", "Living room", 1_000)))

            LocalGalleryRepository(dao).observeItems(GalleryItemKind.Design).test {
                val item = awaitItem().single()
                assertEquals("Living room", item.name)
                assertEquals(GalleryItemKind.Design, item.kind)
                assertEquals(Instant.ofEpochMilli(1_000), item.savedAt)
                assertEquals(null, item.previewPath)
                awaitComplete()
            }
        }

    @Test
    fun gallery_contentLoading_noScansUntilTheyCanBeSaved() =
        runTest {
            LocalGalleryRepository(dao).observeItems(GalleryItemKind.Scan).test {
                assertEquals(emptyList<Any>(), awaitItem())
                awaitComplete()
            }
        }

    @Test
    fun gallery_deletedItemsAreRemovedCompletely_partialFailure() =
        runTest {
            coEvery { dao.delete(any()) } returns Unit
            coEvery { dao.delete("2") } throws SQLiteException("disk I/O error")

            assertEquals(setOf("2"), LocalGalleryRepository(dao).delete(setOf("1", "2", "3")))
            coVerify { dao.delete("3") }
        }

    @Test
    fun gallery_deletedItemsAreRemovedCompletely_otherDatabaseErrorDoesNotStopTheRest() =
        runTest {
            coEvery { dao.delete(any()) } returns Unit
            coEvery { dao.delete("1") } throws IllegalStateException("database is closed")

            assertEquals(setOf("1"), LocalGalleryRepository(dao).delete(setOf("1", "2")))
            coVerify { dao.delete("2") }
        }

    @Test
    fun gallery_deletedItemsAreRemovedCompletely_cancellationIsNotReportedAsFailure() =
        runTest {
            coEvery { dao.delete(any()) } throws CancellationException("left the screen")

            val result = runCatching { LocalGalleryRepository(dao).delete(setOf("1")) }

            assertTrue(result.exceptionOrNull() is CancellationException)
        }
}
