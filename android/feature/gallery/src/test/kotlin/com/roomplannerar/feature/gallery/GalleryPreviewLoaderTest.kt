package com.roomplannerar.feature.gallery

import android.graphics.Bitmap
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real decoding
@Config(sdk = [35])
class GalleryPreviewLoaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val loader = FilePreviewLoader()

    private fun writePicture(
        file: File,
        width: Int,
    ) = file.outputStream().use {
        Bitmap.createBitmap(width, 200, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 0, it)
    }

    @Test
    fun gallery_galleryItemCard_previewIsReadScaledDown() =
        runTest {
            val file = folder.newFile("preview.png")
            writePicture(file, width = 400)

            assertEquals(200, loader.load(file.path, widthPx = 200)?.width)
        }

    @Test
    fun gallery_galleryItemCard_missingOrCorruptedPreview() =
        runTest {
            val corrupted = folder.newFile("broken.png").apply { writeText("not a picture") }

            assertNull(loader.load(corrupted.path, widthPx = 200))
            assertNull(loader.load(folder.root.resolve("none.png").path, widthPx = 200))
        }

    @Test
    fun gallery_galleryItemCard_previewIsKeptUntilTheFileChanges() =
        runTest {
            val file = folder.newFile("preview.png")
            writePicture(file, width = 100)
            assertNull(loader.cached(file.path, widthPx = 200))

            loader.load(file.path, widthPx = 200)

            assertEquals(100, loader.cached(file.path, widthPx = 200)?.width)
            assertNull(loader.cached(file.path, widthPx = 300))
            writePicture(file, width = 120)
            file.setLastModified(file.lastModified() + 5_000)
            // The memory is not checked against the file: reading is.
            assertEquals(100, loader.cached(file.path, widthPx = 200)?.width)
            assertEquals(120, loader.load(file.path, widthPx = 200)?.width)
            assertEquals(120, loader.cached(file.path, widthPx = 200)?.width)
        }

    @Test
    fun gallery_galleryItemCard_previewThatDoesNotFitIntoMemory() =
        runTest {
            val huge = FilePreviewLoader { _, _ -> throw OutOfMemoryError() }

            assertNull(huge.load(folder.newFile("huge.png").path, widthPx = 200))
        }
}
