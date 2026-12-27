package com.roomplannerar.feature.catalog

import android.graphics.Bitmap
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PictureLoaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val discarded = mutableListOf<String>()
    private val loader =
        PictureLoader(
            object : PictureSource {
                override fun observe(url: String) = emptyFlow<Nothing>()

                override fun discard(url: String) {
                    discarded += url
                }
            },
        )

    private fun brokenFile(downloadedAt: Long): File =
        folder.newFile().apply {
            writeText("not a picture")
            setLastModified(downloadedAt)
        }

    @Test
    fun modelCatalog_categoryModelList_pictureThatCannotBeDecodedIsDownloadedAgainOnce() =
        runBlocking {
            val url = "https://example.test/broken.png"
            val first = brokenFile(1_000_000)
            assertNull(loader.decode(url, first, 100))
            // Another card of the same file does not count as another download.
            assertNull(loader.decode(url, first, 100))
            assertFalse(loader.isBroken(url))

            assertNull(loader.decode(url, brokenFile(2_000_000), 100))

            assertTrue(loader.isBroken(url))
            assertEquals(3, discarded.size)
        }

    @Test
    fun modelCatalog_categoryModelList_pictureDownloadedAgainIsShown() =
        runBlocking {
            val url = "https://example.test/repaired.png"
            assertNull(loader.decode(url, brokenFile(1_000_000), 100))

            val repaired = folder.newFile()
            repaired.outputStream().use {
                Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
            }

            assertNotNull(loader.decode(url, repaired, 100))
        }
}
