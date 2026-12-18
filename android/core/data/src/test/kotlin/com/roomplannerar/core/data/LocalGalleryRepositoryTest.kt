package com.roomplannerar.core.data

import app.cash.turbine.test
import com.roomplannerar.core.data.repository.LocalGalleryRepository
import com.roomplannerar.core.database.dao.DesignDao
import com.roomplannerar.core.database.model.DesignEntity
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class LocalGalleryRepositoryTest {
    private val dao = mockk<DesignDao>()

    @Test
    fun gallery_contentLoading_mapsRowsToDomainItems() =
        runTest {
            every { dao.observeAll() } returns flowOf(listOf(DesignEntity("1", "Living room", 1_000)))

            LocalGalleryRepository(dao).observeItems().test {
                val item = awaitItem().single()
                assertEquals("Living room", item.name)
                assertEquals(Instant.ofEpochMilli(1_000), item.updatedAt)
                awaitComplete()
            }
        }
}
