package com.roomplannerar.core.data.catalog

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@Suppress("LargeClass") // one scenario of the specs per test
class ModelDownloadsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val fixtures = mutableListOf<DownloadFixture>()

    @After
    fun close() = fixtures.forEach { it.close() }

    private fun fixture(
        inspector: ModelFileInspector = glbInspector,
        sinks: FileSinks = SyncedFileSinks,
        usableSpace: (File) -> Long = File::getUsableSpace,
        client: OkHttpClient = OkHttpClient(),
    ) = DownloadFixture(File(folder.root, "catalog-models"), inspector, sinks, usableSpace, client)
        .also { fixtures += it }

    private fun DownloadFixture.held(number: Int) = model(number, serve = Served(glb(number), holdAt = HALF))

    /** Downloads the model without inserting it. */
    private fun DownloadFixture.cache(model: CatalogModel) {
        val list = list(model.categoryId)
        list.tap(model)
        awaitDownloaded(list, model)
        until { inserted.isNotEmpty() }
        inserted.clear()
        list.close()
    }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_firstSelectionDownloadsAndHandsOffTheModel() =
        with(fixture()) {
            val (oslo, served) = held(1)
            val list = list()
            assertEquals(ModelCardState.NotDownloaded, card(list, oslo))
            assertEquals(SelectResult.Downloading, list.tap(oslo))
            await(list, oslo) { it is ModelCardState.Downloading && it.percent == 50 }
            served.release()
            assertInserted(oslo)
            assertArrayEquals(glb(1), inserted.single().file.readBytes())
            assertTrue(temporaryFiles().isEmpty())
            assertEquals(SelectResult.Ignored, list.tap(oslo))
            assertEquals(1, inserted.size)
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_anotherModelSelectedDuringDownload() =
        with(fixture()) {
            val (oslo, osloFile) = held(1)
            val (bergen, _) = model(2)
            val list = list()
            list.tap(oslo)
            until { osloFile.requests.get() == 1 }
            list.tap(bergen)
            assertInserted(bergen)
            osloFile.release()
            assertEquals(ModelCardState.NotDownloaded, card(list, oslo))
            until { temporaryFiles().isEmpty() }
            assertNull(store.find(oslo.id))
            assertEquals(1, inserted.size)
            assertTrue(log.isEmpty())
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_aDownloadedModelSelectedDuringDownload() =
        with(fixture()) {
            val (bergen, _) = model(2)
            cache(bergen)
            val (oslo, osloFile) = held(1)
            val list = list()
            list.tap(oslo)
            assertEquals(SelectResult.Ready, list.tap(bergen))
            osloFile.release()
            assertInserted(bergen)
            until { temporaryFiles().isEmpty() }
            assertNull(store.find(oslo.id))
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_newSelectionWhileThePreviousOneIsVerified() {
        val verified = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var first = true
        val inspector =
            ModelFileInspector {
                if (first) {
                    first = false
                    verified.complete(Unit)
                    release.await()
                }
                ModelInspection.Ready
            }
        with(fixture(inspector)) {
            val (oslo, _) = model(1)
            val (bergen, _) = model(2)
            val list = list()
            list.tap(oslo)
            runBlocking { withTimeout(5_000) { verified.await() } }
            assertNull((card(list, oslo) as ModelCardState.Downloading).percent)
            list.tap(bergen)
            release.complete(Unit)
            assertInserted(bergen)
            until { temporaryFiles().isEmpty() }
            assertNull(store.find(oslo.id))
        }
    }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_selectionRacingTheCompletionInsertsExactlyOne() =
        with(fixture()) {
            repeat(30) { round ->
                inserted.clear()
                val (first, _) = model(100 + round, bytes = glb(round, 64), path = "/a$round")
                val (second, _) = model(200 + round, bytes = glb(round, 64), path = "/b$round")
                val list = list()
                list.tap(first)
                Thread.sleep((round % 6).toLong())
                val result = list.tap(second)
                until { inserted.isNotEmpty() }
                Thread.sleep(20)
                val expected = if (result == SelectResult.Ignored) first else second
                assertEquals(listOf(expected.id), inserted.map { it.model.id })
                list.close()
            }
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_theSameSelectionTwiceDoesNotRestart() =
        with(fixture()) {
            val (oslo, served) = held(1)
            val list = list()
            list.tap(oslo)
            until { served.requests.get() == 1 }
            assertEquals(SelectResult.Downloading, list.tap(oslo))
            served.release()
            assertInserted(oslo)
            assertEquals(1, served.requests.get())
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_userLeavesTheCategoryDuringDownload() =
        with(fixture()) {
            val (oslo, served) = held(1)
            val list = list()
            list.tap(oslo)
            list.close()
            served.release()
            awaitDownloaded(list(), oslo)
            drain()
            assertTrue(inserted.isEmpty())
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_returnDuringTheDownloadAndSelectAgain() =
        with(fixture()) {
            val (oslo, served) = held(1)
            list().apply {
                tap(oslo)
                close()
            }
            val back = list()
            assertTrue(card(back, oslo) is ModelCardState.Downloading)
            back.tap(oslo)
            served.release()
            assertInserted(oslo)
            assertEquals(1, served.requests.get())
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_returnWithoutSelectingDoesNotInsert() =
        with(fixture()) {
            val (oslo, served) = held(1)
            list().apply {
                tap(oslo)
                close()
            }
            val back = list()
            served.release()
            awaitDownloaded(back, oslo)
            drain()
            assertTrue(inserted.isEmpty())
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_newSelectionAfterReturningCancelsTheSameCategory() =
        with(fixture()) {
            val (oslo, served) = held(1)
            list().apply {
                tap(oslo)
                close()
            }
            val (bergen, _) = model(2)
            list().tap(bergen)
            served.release()
            assertInserted(bergen)
            until { temporaryFiles().isEmpty() }
            assertNull(store.find(oslo.id))
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_backgroundDownloadFailsAfterLeavingTheCategory() =
        with(fixture()) {
            val (oslo, served) = model(1, serve = Served(glb(1), holdAt = HALF, breakAfterHold = true))
            list().apply {
                tap(oslo)
                close()
            }
            served.release()
            until { log.isNotEmpty() }
            val back = list()
            assertEquals(ModelCardState.NotDownloaded, card(back, oslo))
            served.breakAfterHold = false
            back.tap(oslo)
            assertInserted(oslo)
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_selectionInAnotherCategoryKeepsTheBackgroundDownload() =
        with(fixture()) {
            val (chair, chairFile) = held(1)
            list().apply {
                tap(chair)
                close()
            }
            val (table, _) = model(2, category = TABLES)
            list(TABLES).tap(table)
            assertInserted(table)
            chairFile.release()
            awaitDownloaded(list(), chair)
            drain()
            assertInserted(table)
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_selectionOfflineWithoutTheFile() =
        with(fixture()) {
            monitor.state.value = false
            val (oslo, served) = model(1)
            val list = list()
            assertEquals(SelectResult.Offline, list.tap(oslo))
            assertEquals(ModelCardState.NotDownloaded, card(list, oslo))
            assertEquals(0, served.requests.get())
            assertTrue(inserted.isEmpty())
        }

    @Test
    fun connectivity_userNetworkActionsGiveFeedbackWhileOffline_tapOnAModelThatIsNotDownloadedWhileOffline() =
        with(fixture()) {
            monitor.state.value = false
            val (oslo, served) = model(1)
            val list = list()
            assertEquals(SelectResult.Offline, list.tap(oslo))
            assertEquals(ModelCardState.NotDownloaded, card(list, oslo))
            assertEquals(0, served.requests.get())
        }

    @Test
    fun connectivity_userNetworkActionsGiveFeedbackWhileOffline_tapOnADownloadedModelWhileOffline() =
        with(fixture()) {
            val (oslo, _) = model(1)
            cache(oslo)
            monitor.state.value = false
            assertEquals(SelectResult.Ready, list().tap(oslo))
            assertInserted(oslo)
        }

    @Test
    fun connectivity_userNetworkActionsGiveFeedbackWhileOffline_actionSucceedsWithConnection() =
        with(fixture()) {
            val (oslo, served) = held(1)
            val list = list()
            list.tap(oslo)
            await(list, oslo) { it is ModelCardState.Downloading }
            served.release()
            awaitDownloaded(list, oslo)
        }

    @Test
    fun connectivity_interruptedDownloadsEndInARetryableState_connectionLostDuringModelDownload() =
        with(fixture()) {
            val (oslo, served) = held(1)
            val list = list()
            list.tap(oslo)
            until { served.requests.get() == 1 }
            monitor.state.value = false // the socket is still open: no read error yet
            assertEquals(DownloadFailure.Offline, awaitFailed(list, oslo))
            until { temporaryFiles().isEmpty() }
            assertNull(store.find(oslo.id))
            drain()
            assertTrue(inserted.isEmpty())
        }

    @Test
    fun connectivity_interruptedDownloadsEndInARetryableState_downloadFailsWithAServerError() =
        with(fixture()) {
            val (oslo, _) = model(1, serve = Served(glb(1), status = 500))
            val (gone, _) = model(2, serve = Served(glb(2), status = 404))
            val list = list()
            list.tap(oslo)
            assertEquals(DownloadFailure.Server, awaitFailed(list, oslo))
            list.tap(gone)
            assertEquals(DownloadFailure.NotFound, awaitFailed(list, gone))
            assertEquals(
                listOf(
                    "model_download_failed error_code=server_error status=500",
                    "model_download_failed error_code=not_found status=404",
                ),
                log,
            )
        }

    @Test
    fun connectivity_interruptedDownloadsEndInARetryableState_retryAfterTheConnectionReturns() =
        with(fixture()) {
            val (oslo, served) = model(1, serve = Served(glb(1), holdAt = HALF, breakAfterHold = true))
            val list = list()
            list.tap(oslo)
            served.release()
            assertEquals(DownloadFailure.Server, awaitFailed(list, oslo))
            served.breakAfterHold = false
            list.tap(oslo)
            assertInserted(oslo)
            assertEquals(2, served.requests.get())
        }

    @Test
    fun connectivity_interruptedDownloadsEndInARetryableState_noAutomaticRestartOfAnInterruptedDownload() =
        with(fixture()) {
            val (oslo, served) = held(1)
            val list = list()
            list.tap(oslo)
            until { served.requests.get() == 1 }
            monitor.state.value = false
            awaitFailed(list, oslo)
            monitor.state.value = true
            Thread.sleep(100)
            assertEquals(1, served.requests.get())
            assertTrue(card(list, oslo) is ModelCardState.Failed)
        }

    @Test
    fun connectivity_interruptedDownloadsEndInARetryableState_truncatedFileIsNotMarkedAsAvailable() =
        with(fixture()) {
            val bytes = glb(1)
            val (short, _) = model(1, bytes = bytes, serve = Served(bytes.copyOf(HALF), chunked = true))
            val (wrongSum, _) = model(2, serve = Served(glb(99)))
            val list = list()
            listOf(short, wrongSum).forEach {
                list.tap(it)
                assertEquals(DownloadFailure.Corrupted, awaitFailed(list, it))
                assertNull(store.find(it.id))
            }
            assertTrue(temporaryFiles().isEmpty())
            assertTrue(inserted.isEmpty())
        }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_moreBytesThanDeclaredStopTheDownload() =
        with(fixture()) {
            val bytes = glb(1)
            // The rest of the body is never released: the failure comes from the extra bytes alone.
            val served = Served(bytes + ByteArray(HALF), holdAt = bytes.size + 1, chunked = true)
            val (oslo, _) = model(1, bytes = bytes, serve = served)
            val list = list()
            list.tap(oslo)
            assertEquals(DownloadFailure.Corrupted, awaitFailed(list, oslo))
            until { temporaryFiles().isEmpty() }
        }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_notEnoughStorage() {
        val full =
            FileSinks {
                object : OutputStream() {
                    override fun write(b: Int) = throw IOException("write failed: ENOSPC (No space left on device)")
                }
            }
        with(fixture(sinks = full)) {
            val (oslo, _) = model(1)
            val list = list()
            list.tap(oslo)
            assertEquals(DownloadFailure.NoSpace, awaitFailed(list, oslo))
            assertEquals(ListEvent.NoSpace, runBlocking { withTimeout(5_000) { list.events.first() } })
            assertTrue(temporaryFiles().isEmpty())
            assertNull(store.find(oslo.id))
        }
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_notEnoughStorageIsSeenBeforeTheRequest() =
        with(fixture()) {
            val (small, served) = model(1)
            val huge = small.copy(file = small.file.copy(sizeBytes = Long.MAX_VALUE))
            val list = list()
            list.tap(huge)
            assertEquals(DownloadFailure.NoSpace, awaitFailed(list, huge))
            assertEquals(0, served.requests.get())
        }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_downloadedFileCannotBeOpenedAsAModel() =
        with(fixture()) {
            val bytes = ByteArray(100) { 1 }
            val (broken, _) = model(1, bytes = bytes)
            val list = list()
            list.tap(broken)
            assertEquals(DownloadFailure.Corrupted, awaitFailed(list, broken))
            assertNull(store.find(broken.id))
            assertTrue(temporaryFiles().isEmpty())
            assertTrue(inserted.isEmpty())
            list.close()
            assertEquals(ModelCardState.NotDownloaded, card(list(), broken))
        }

    @Test
    fun modelCatalog_categoryModelList_downloadedAndNotDownloadedModels() =
        with(fixture()) {
            val (first, _) = model(1)
            val (second, _) = model(2)
            cache(first)
            val list = list()
            assertEquals(ModelCardState.Downloaded, card(list, first))
            assertEquals(ModelCardState.NotDownloaded, card(list, second))
        }

    @Test
    fun modelCatalog_downloadedModelsAreCachedOnTheDevice_cachedModelSelectedOffline() =
        with(fixture()) {
            val (oslo, served) = model(1)
            cache(oslo)
            // A new process over the same directory.
            val next = fixture()
            next.monitor.state.value = false
            assertEquals(SelectResult.Ready, next.list().tap(oslo))
            next.assertInserted(oslo)
            assertEquals(1, served.requests.get())
        }

    @Test
    fun modelCatalog_downloadedModelsAreCachedOnTheDevice_twoModelsWithTheSameFileName() =
        with(fixture()) {
            val (first, _) = model(1, path = "/1/chair.glb")
            val (second, _) = model(2, path = "/2/chair.glb")
            cache(first)
            list().tap(second)
            assertInserted(second)
            assertArrayEquals(glb(1), checkNotNull(store.find(first.id)).file.readBytes())
            assertArrayEquals(glb(2), inserted.single().file.readBytes())
        }

    @Test
    fun modelCatalog_downloadedModelsAreCachedOnTheDevice_cachedFileRemovedByTheSystem() =
        with(fixture()) {
            val (oslo, served) = model(1)
            cache(oslo)
            checkNotNull(store.find(oslo.id)).file.delete()
            val list = list()
            assertEquals(ModelCardState.NotDownloaded, card(list, oslo))
            assertEquals(SelectResult.Downloading, list.tap(oslo))
            assertInserted(oslo)
            assertEquals(2, served.requests.get())
        }

    @Test
    fun modelCatalog_downloadedModelsAreCachedOnTheDevice_modelRemovedFromTheCatalogKeepsItsFile() =
        with(fixture()) {
            val (oslo, _) = model(1)
            cache(oslo)
            val (bergen, _) = model(2) // the new catalog has only this one
            list().tap(bergen)
            assertInserted(bergen)
            assertTrue(checkNotNull(store.find(oslo.id)).file.isFile)
        }

    @Test
    fun modelCatalog_downloadedModelsAreCachedOnTheDevice_temporaryFilesOfAKilledProcessAreRemoved() {
        val directory = File(folder.root, "catalog-models").apply { mkdirs() }
        File(directory, "model-123.tmp").writeText("half")
        with(fixture()) {
            assertNull(store.find(uuid(1)))
            assertTrue(temporaryFiles().isEmpty())
        }
    }

    @Test
    fun modelCatalog_modelVersionUpdates_newModelVersionWithConnection() =
        with(fixture()) {
            val (old, _) = model(1)
            cache(old)
            val (new, served) = model(1, version = 2, bytes = glb(7), serve = Served(glb(7), holdAt = HALF))
            val list = list()
            assertEquals(ModelCardState.Downloaded, card(list, new))
            assertEquals(SelectResult.Downloading, list.tap(new))
            await(list, new) { it is ModelCardState.Downloading }
            assertEquals(1L, store.find(new.id)?.version)
            served.release()
            assertInserted(new)
            assertEquals(2L, inserted.single().version)
            assertEquals(1, File(folder.root, "catalog-models").list()?.size)
        }

    @Test
    fun modelCatalog_modelVersionUpdates_newModelVersionOffline() =
        with(fixture()) {
            val (old, _) = model(1)
            cache(old)
            monitor.state.value = false
            val (new, served) = model(1, version = 2)
            assertEquals(SelectResult.Ready, list().tap(new))
            assertInserted(new)
            assertEquals(1L, inserted.single().version)
            assertEquals(0, served.requests.get())
        }

    @Test
    fun modelCatalog_modelVersionUpdates_newModelVersionFailsToDownload() =
        with(fixture()) {
            val (old, _) = model(1)
            cache(old)
            val (new, served) = model(1, version = 2, bytes = glb(7), serve = Served(glb(7), status = 500))
            val list = list()
            list.tap(new)
            assertInserted(new)
            assertEquals(1L, inserted.single().version)
            assertArrayEquals(glb(1), inserted.single().file.readBytes())
            assertEquals(ModelCardState.Downloaded, card(list, new))
            assertTrue(log.isEmpty())
            list.close()

            served.status = 200
            inserted.clear()
            list().tap(new)
            until { inserted.isNotEmpty() }
            assertEquals(2L, inserted.single().version)
        }

    @Test
    fun modelCatalog_modelVersionUpdates_connectionLostDuringTheUpdateInsertsTheStoredVersion() =
        with(fixture()) {
            val (old, _) = model(1)
            cache(old)
            val (new, served) = model(1, version = 2, bytes = glb(7), serve = Served(glb(7), holdAt = HALF))
            list().tap(new)
            until { served.requests.get() == 1 }
            monitor.state.value = false
            assertInserted(new)
            assertEquals(1L, inserted.single().version)
            assertTrue(log.isEmpty())
            assertFalse(store.find(new.id)?.version == 2L)
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_leavingBetweenTheCompletionAndTheInsertionInsertsNothing() =
        with(fixture()) {
            val (oslo, served) = held(1)
            val list = list()
            list.tap(oslo)
            val back = CountDownLatch(1)
            val closed = CountDownLatch(1)
            main.executor.execute {
                back.await() // the main thread is busy while the download ends
                list.close()
                closed.countDown()
            }
            served.release()
            awaitDownloaded(downloads.openList(CHAIRS), oslo)
            back.countDown()
            assertTrue(closed.await(5, TimeUnit.SECONDS))
            drain()
            assertTrue(inserted.isEmpty())
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_aNewTapReplacesAModelThatIsNotInsertedYet() =
        with(fixture()) {
            val (oslo, _) = model(1)
            val (bergen, _) = model(2)
            cache(oslo)
            cache(bergen)
            val list = downloads.openList(CHAIRS)
            // Both taps before the screen gets to insert anything.
            assertEquals(SelectResult.Ready, list.tap(oslo))
            assertEquals(SelectResult.Ready, list.tap(bergen))
            consume(list)
            assertInserted(bergen)
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_twoListsOfOneCategoryInsertOnce() =
        with(fixture()) {
            val (oslo, served) = held(1)
            val leaving = list()
            val entering = list()
            leaving.tap(oslo)
            entering.tap(oslo)
            served.release()
            awaitDownloaded(entering, oslo)
            drain()
            assertEquals(1, inserted.size)
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_closingAnotherListKeepsTheWaitingSelection() =
        with(fixture()) {
            val (oslo, served) = held(1)
            val leaving = list()
            val entering = list()
            entering.tap(oslo)
            leaving.close()
            served.release()
            assertInserted(oslo)
        }

    @Test
    fun modelCatalog_modelVersionUpdates_theVersionChangesDuringTheDownload() =
        with(fixture()) {
            val (old, oldFile) = held(1)
            val list = list()
            list.tap(old)
            until { oldFile.requests.get() == 1 }
            val (new, _) = model(1, version = 2, bytes = glb(7))
            list.tap(new)
            assertInserted(new)
            oldFile.release()
            until { temporaryFiles().isEmpty() }
            assertEquals(2L, inserted.single().version)
            assertEquals(2L, store.find(new.id)?.version)
        }

    @Test
    fun modelCatalog_modelVersionUpdates_aDamagedUpdateInsertsTheStoredVersion() =
        with(fixture()) {
            val (old, _) = model(1)
            cache(old)
            val (new, _) = model(1, version = 2, bytes = glb(7), serve = Served(glb(8)))
            list().tap(new)
            assertInserted(new)
            assertEquals(1L, inserted.single().version)
            assertTrue(log.isEmpty())
            assertTrue(temporaryFiles().isEmpty())
        }

    @Test
    fun modelCatalog_modelVersionUpdates_noSpaceForTheUpdateInsertsTheStoredVersion() =
        with(fixture()) {
            val (old, _) = model(1)
            cache(old)
            val (new, served) = model(1, version = 2, bytes = glb(7))
            val huge = new.copy(file = new.file.copy(sizeBytes = Long.MAX_VALUE))
            val list = list()
            list.tap(huge)
            assertInserted(huge)
            assertEquals(1L, inserted.single().version)
            assertEquals(0, served.requests.get())
            assertTrue(log.isEmpty())
        }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_theCancelledDownloadFreesItsSpaceFirst() {
        val release = CountDownLatch(1)
        var first = true
        // The first download is slow to close its output, so its temporary file stays a while after the cancel.
        val slow =
            FileSinks { file ->
                val stream = SyncedFileSinks.open(file)
                if (!first) return@FileSinks stream
                first = false
                object : FilterOutputStream(stream) {
                    override fun close() {
                        release.await(5, TimeUnit.SECONDS)
                        super.close()
                    }
                }
            }
        val directory = File(folder.root, "catalog-models")
        val room = { _: File -> 250_000L - directory.listFiles().orEmpty().sumOf { it.length() } }
        with(fixture(sinks = slow, usableSpace = room)) {
            val (oslo, _) = held(1)
            val (bergen, _) = model(2)
            val list = list()
            list.tap(oslo)
            until { directory.listFiles().orEmpty().any { it.length() >= HALF } }
            list.tap(bergen)
            Thread.sleep(200)
            release.countDown()
            assertInserted(bergen)
        }
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_aFileThatCouldNotBeCheckedIsNotCalledDamaged() {
        val found = ArrayDeque(listOf(ModelInspection.NotChecked, ModelInspection.Ready))
        with(fixture({ found.removeFirst() })) {
            val (oslo, served) = model(1)
            val list = list()
            list.tap(oslo)
            assertEquals(DownloadFailure.NotChecked, awaitFailed(list, oslo))
            assertNull(store.find(oslo.id))
            assertTrue(temporaryFiles().isEmpty())
            assertTrue(inserted.isEmpty())
            assertEquals(listOf("model_download_failed error_code=unknown status=-"), log.toList())
            // "Tap to retry": the file is downloaded and checked again.
            assertEquals(SelectResult.Downloading, list.tap(oslo))
            assertInserted(oslo)
            assertEquals(2, served.requests.get())
        }
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_aFailingCheckIsNotADamagedFile() =
        with(fixture({ error("engine") })) {
            val (oslo, _) = model(1)
            val list = list()
            list.tap(oslo)
            assertEquals(DownloadFailure.NotChecked, awaitFailed(list, oslo))
            assertNull(store.find(oslo.id))
            assertTrue(temporaryFiles().isEmpty())
        }

    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_cancellationDuringTheCheckLeavesNothing() {
        val checking = CompletableDeferred<Unit>()
        var first = true
        val inspector =
            ModelFileInspector {
                if (first) {
                    first = false
                    checking.complete(Unit)
                    awaitCancellation()
                }
                ModelInspection.Ready
            }
        with(fixture(inspector)) {
            val (oslo, _) = model(1)
            val (bergen, _) = model(2)
            val list = list()
            list.tap(oslo)
            runBlocking { withTimeout(5_000) { checking.await() } }
            list.tap(bergen)
            assertInserted(bergen)
            until { temporaryFiles().isEmpty() }
            assertNull(store.find(oslo.id))
            assertEquals(ModelCardState.NotDownloaded, card(list, oslo))
            assertTrue(log.isEmpty())
            inserted.clear()
            val next = list()
            next.tap(oslo)
            assertInserted(oslo)
        }
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_errorCodesOfTheAnalyticsList() {
        val client = OkHttpClient.Builder().readTimeout(300, TimeUnit.MILLISECONDS).build()
        with(fixture(client = client)) {
            val (slow, _) = held(1)
            val (busy, busyFile) = model(2, serve = Served(glb(2), status = 429))
            val (broken, _) = model(3, serve = Served(glb(3), holdAt = HALF, breakAfterHold = true).apply { release() })
            val list = list()
            val failures =
                listOf(slow, busy, broken).map {
                    list.tap(it)
                    awaitFailed(list, it)
                }
            assertEquals(listOf("timeout", "server_error", "server_error"), failures.map { it.errorCode })
            assertEquals(1, busyFile.requests.get()) // a model is never retried by itself
            assertEquals(
                listOf(
                    "network_unavailable",
                    "timeout",
                    "not_found",
                    "server_error",
                    "storage_full",
                    "file_corrupted",
                    "unknown",
                    "unknown",
                ),
                DownloadFailure.entries.map { it.errorCode },
            )
        }
    }

    private companion object {
        const val HALF = 100_000
    }
}
