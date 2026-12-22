package com.roomplannerar.core.data.launch

import com.roomplannerar.core.network.launch.LaunchPart
import com.roomplannerar.core.network.launch.MAX_BODY_BYTES
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LaunchCacheStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val body = """{"models":[]}""".toByteArray()

    private fun store(origin: String = "https://api.test:443") =
        FileLaunchCacheStore(
            File(folder.root, "launch"),
            origin,
        )

    @Test
    fun appLaunch_launchDataCache_successfulLoadStoresBodyByteForByteWithEtag() {
        val store = store()
        assertTrue(store.write(LaunchPart.Models, "W/\"abc\"", body, 1L))
        val cached = store.read(LaunchPart.Models)!!
        assertArrayEquals(body, cached.body)
        assertEquals("W/\"abc\"", cached.etag)
    }

    @Test
    fun appLaunch_launchDataCache_partsAreIndependentAndWriteReplacesOldCopy() {
        val store = store()
        store.write(LaunchPart.Models, "\"1\"", body, 1L)
        assertNull(store.read(LaunchPart.Tags))
        val newer = """{"models":[],"x":1}""".toByteArray()
        store.write(LaunchPart.Models, null, newer, 2L)
        val cached = store.read(LaunchPart.Models)!!
        assertArrayEquals(newer, cached.body)
        assertNull(cached.etag)
    }

    @Test
    fun appLaunch_launchDataCache_copyFromAnotherOriginIsMissing() {
        store("https://a:443").write(LaunchPart.Models, null, body, 1L)
        assertNull(store("https://b:443").read(LaunchPart.Models))
    }

    @Test
    fun appLaunch_launchDataCache_corruptedCachedPartIsMissing() {
        val store = store()
        store.write(LaunchPart.Models, "\"1\"", body, 1L)
        val file = File(folder.root, "launch/models.part")
        file.writeBytes(file.readBytes().copyOf(10))
        assertNull(store.read(LaunchPart.Models))
        file.writeText("garbage")
        assertNull(store.read(LaunchPart.Models))
    }

    @Test
    fun appLaunch_launchDataCache_unknownFormatVersionIsMissing() {
        val store = store()
        store.write(LaunchPart.Models, null, body, 1L)
        val file = File(folder.root, "launch/models.part")
        val bytes = file.readBytes()
        bytes[3] = 9
        file.writeBytes(bytes)
        assertNull(store.read(LaunchPart.Models))
    }

    @Test
    fun appLaunch_launchDataCache_invalidStoredStructureIsMissing() {
        val store = store()
        store.write(LaunchPart.Models, null, """{"models":5}""".toByteArray(), 1L)
        assertNull(store.read(LaunchPart.Models))
    }

    @Test
    fun appLaunch_launchDataCache_failedWriteKeepsTheOldCopyWhole() {
        val store = store()
        store.write(LaunchPart.Models, "\"1\"", body, 1L)
        File(folder.root, "launch/models.tmp").mkdirs() // a directory in place of the temp file fails the write
        assertFalse(store.write(LaunchPart.Models, "\"2\"", "{\"models\":[1]}".toByteArray(), 2L))
        assertEquals("\"1\"", store.read(LaunchPart.Models)!!.etag)
    }

    @Test
    fun appLaunch_launchDataCache_temporaryFilesAreRemovedAtColdStart() {
        val store = store()
        store.write(LaunchPart.Models, null, body, 1L)
        val leftover = File(folder.root, "launch/guide.tmp").apply { writeText("x") }
        store.cleanTemporaryFiles()
        assertFalse(leftover.exists())
        assertNotNull(store.read(LaunchPart.Models))
    }

    @Test
    fun appLaunch_softUpdateCanBePostponed_laterRecordRoundTripsAndSurvivesGarbage() {
        val file = File(folder.root, "later")
        val store = FileUpdateLaterStore(file)
        assertNull(store.read())
        store.write(LaterRecord("2.1.0", 42L))
        assertEquals(LaterRecord("2.1.0", 42L), store.read())
        file.writeText("junk")
        assertNull(store.read())
    }

    @Test
    fun appLaunch_launchDataCache_concurrentWritesOfOnePartLeaveOneWholeCopy() {
        val store = store()
        val bodies = (1..8).map { """{"models":[],"n":$it}""".toByteArray() }
        val pool =
            java.util.concurrent.Executors
                .newFixedThreadPool(8)
        try {
            repeat(50) {
                bodies
                    .map { body -> pool.submit<Boolean> { store.write(LaunchPart.Models, null, body, 1L) } }
                    .forEach { assertTrue(it.get()) }
                val cached = store.read(LaunchPart.Models)
                assertNotNull(cached)
                assertTrue(bodies.any { it.contentEquals(cached!!.body) })
            }
        } finally {
            pool.shutdown()
        }
    }

    @Test
    fun appLaunch_launchDataCache_unsendableEtagIsStoredAsNone() {
        val store = store()
        store.write(LaunchPart.Models, "\"\u00e9\"", body, 1L)
        assertNull(store.read(LaunchPart.Models)!!.etag)
    }

    @Test
    fun appLaunch_launchDataCache_bodyOverTheLimitIsNotWrittenAndTheOldCopyStays() {
        val store = store()
        assertTrue(store.write(LaunchPart.Models, null, body, 1L))
        assertFalse(store.write(LaunchPart.Models, null, ByteArray(MAX_BODY_BYTES + 1), 2L))
        assertArrayEquals(body, store.read(LaunchPart.Models)!!.body)
    }
}
