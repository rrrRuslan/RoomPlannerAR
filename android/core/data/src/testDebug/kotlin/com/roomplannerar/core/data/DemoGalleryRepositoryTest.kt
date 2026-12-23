// detekt treats only src/test as test code; test names follow <capability>_<requirement>_<scenario>.
@file:Suppress("FunctionNaming")

package com.roomplannerar.core.data

import android.graphics.BitmapFactory
import com.roomplannerar.core.data.gallery.DateGroup
import com.roomplannerar.core.data.gallery.groupByDate
import com.roomplannerar.core.data.model.GalleryItemKind
import com.roomplannerar.core.data.repository.DemoGalleryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

private const val LONG_NAME = 60
private const val PREVIEW_WIDTH = 64

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real PNG files
@Config(sdk = [35])
class DemoGalleryRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val clock = Clock.fixed(Instant.parse("2026-12-14T12:00:00Z"), ZoneOffset.UTC)
    private val repository by lazy { DemoGalleryRepository(clock, folder.root) }

    @Test
    fun gallery_groupingByDate_demoDataHasEveryGroupForBothKinds() =
        runTest {
            GalleryItemKind.entries.forEach { kind ->
                val items = repository.observeItems(kind).first()

                assertEquals(DateGroup.entries, groupByDate(items, clock).map { it.group })
                assertTrue(items.all { it.kind == kind })
                assertTrue(items.any { it.name.length > LONG_NAME })
            }
        }

    @Test
    fun gallery_galleryUpdatesAfterDeletion_demoItemsDisappear() =
        runTest {
            val first = repository.observeItems(GalleryItemKind.Design).first().first()

            assertEquals(emptySet<String>(), repository.delete(setOf(first.id)))

            assertTrue(repository.observeItems(GalleryItemKind.Design).first().none { it.id == first.id })
        }

    @Test
    fun gallery_galleryItemCard_demoDataHasItemsWithAndWithoutPreview() =
        runTest {
            GalleryItemKind.entries.forEach { kind ->
                val (with, without) = repository.observeItems(kind).first().partition { it.previewPath != null }

                assertTrue(with.isNotEmpty() && without.isNotEmpty())
                with.forEach { assertEquals(PREVIEW_WIDTH, BitmapFactory.decodeFile(it.previewPath).width) }
            }
        }

    @Test
    fun gallery_deletedItemsAreRemovedCompletely_previewFileIsDeleted() =
        runTest {
            val items = repository.observeItems(GalleryItemKind.Design).first().filter { it.previewPath != null }
            val (deleted, kept) = items.map { File(it.previewPath.orEmpty()) }.let { it.first() to it.drop(1) }

            repository.delete(setOf(items.first().id))

            assertTrue(!deleted.exists())
            assertTrue(kept.isNotEmpty() && kept.all { it.exists() })
        }
}
