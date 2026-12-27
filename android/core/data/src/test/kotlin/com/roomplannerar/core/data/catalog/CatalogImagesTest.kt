package com.roomplannerar.core.data.catalog

import com.roomplannerar.core.data.connectivity.ReconnectRetryCoordinator
import com.roomplannerar.core.data.launch.FakeForeground
import com.roomplannerar.core.data.launch.FakeMonitor
import com.roomplannerar.core.network.asset.AssetFetcher
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap

class CatalogImagesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = AssetServer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val monitor = FakeMonitor(true)
    private val coordinator = ReconnectRetryCoordinator(monitor, FakeForeground(), scope)
    private val inUse = MutableSharedFlow<Set<String>>(replay = 1)
    private val picture = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 1, 2)

    /** The last state of every observed URL. */
    private val seen = ConcurrentHashMap<String, ImageState>()

    @After
    fun close() {
        scope.cancel()
        server.close()
    }

    private val directory get() = File(folder.root, "catalog-images")

    private fun images() =
        CatalogImages(directory, AssetFetcher(OkHttpClient()), monitor, coordinator, inUse, scope, Dispatchers.IO)

    private fun CatalogImages.await(url: String): ImageState =
        runBlocking { withTimeout(5_000) { observe(url).first { it != ImageState.Loading } } }

    private fun CatalogImages.show(url: String): Job = observe(url).onEach { seen[url] = it }.launchIn(scope)

    private fun until(predicate: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (!predicate()) {
            check(System.nanoTime() < end) { "condition not reached" }
            Thread.sleep(5)
        }
    }

    private fun serve(
        path: String,
        file: Served = Served(picture),
    ): Pair<String, Served> = server.url(path) to server.serve(path, file)

    private fun busy(
        path: String,
        retryAfter: String,
        status: Int = 429,
    ) = serve(path, Served(picture, status = status, headers = mapOf("Retry-After" to retryAfter)))

    /** A port where nothing listens: what a lost connection looks like to the client. */
    private fun freePort() = ServerSocket(0).use { it.localPort }

    @Test
    fun modelCatalog_categoryModelList_previewsOffline() {
        val (url, served) = serve("/seen")
        assertArrayEquals(picture, (images().await(url) as ImageState.Ready).file.readBytes())

        monitor.state.value = false
        val next = images() // a new process
        assertArrayEquals(picture, (next.await(url) as ImageState.Ready).file.readBytes())
        assertEquals(ImageState.Unavailable, next.await("http://127.0.0.1:${freePort()}/never"))
        assertEquals(1, served.requests.get())
    }

    @Test
    fun connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_missingPreviewsLoadAfterTheConnectionReturns() {
        monitor.state.value = false
        val port = freePort()
        val url = "http://127.0.0.1:$port/preview"
        images().show(url)
        until { seen[url] == ImageState.Unavailable }
        Thread.sleep(100) // registered for the retry
        val late = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 0)
        late.createContext("/") { exchange ->
            exchange.sendResponseHeaders(200, picture.size.toLong())
            exchange.responseBody.use { it.write(picture) }
        }
        late.start()
        try {
            monitor.state.value = true
            until { seen[url] is ImageState.Ready }
        } finally {
            late.stop(0)
        }
    }

    @Test
    fun connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_nothingFailedSoNothingIsRequestedAgain() {
        val (url, served) = serve("/seen")
        images().show(url)
        until { seen[url] is ImageState.Ready }
        monitor.state.value = false
        Thread.sleep(100) // the loss is seen before the restore
        val restored = CompletableDeferred<Unit>()
        coordinator.markFailed("sentinel") { restored.complete(Unit) }
        monitor.state.value = true
        runBlocking { withTimeout(5_000) { restored.await() } }
        Thread.sleep(100)
        assertEquals(1, served.requests.get())
    }

    @Test
    fun connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_sameDataShownOnSeveralScreens() {
        val (url, served) = serve("/shared", Served(picture, holdAt = 2))
        val images = images()
        val screens = listOf(images.show(url), images.show(url))
        until { served.requests.get() == 1 }
        served.release()
        screens.forEach { _ -> until { seen[url] is ImageState.Ready } }
        assertEquals(1, served.requests.get())
    }

    @Test
    fun modelCatalog_categoryModelList_atMostSixPicturesAreRequestedAtOnce() {
        val files = (1..30).map { serve("/$it", Served(picture, holdAt = 2)) }
        val images = images()
        files.forEach { (url, _) -> images.show(url) }

        fun requested() = files.sumOf { it.second.requests.get() }
        until { requested() == 6 }
        Thread.sleep(300)
        assertEquals(6, requested())
        files.forEach { it.second.release() }
        until { files.all { seen[it.first] is ImageState.Ready } }
        assertEquals(30, requested())
    }

    @Test
    fun modelCatalog_categoryModelList_aPictureNobodyNeedsIsNotRequested() {
        val held = (1..6).map { serve("/$it", Served(picture, holdAt = 2)) }
        val (url, served) = serve("/scrolled-away")
        val images = images()
        held.forEach { images.show(it.first) }
        until { held.sumOf { it.second.requests.get() } == 6 }
        val job = images.show(url)
        Thread.sleep(100)
        job.cancel()
        held.forEach { it.second.release() }
        until { held.all { seen[it.first] is ImageState.Ready } }
        Thread.sleep(100)
        assertEquals(0, served.requests.get())
        assertTrue(images.await(url) is ImageState.Ready) // the next observer requests it
    }

    @Test
    fun modelCatalog_categoryModelList_aBusyServerIsAskedOnceMore() {
        val (url, served) = busy("/busy", retryAfter = "0")
        served.statuses = listOf(429)
        served.status = 200
        assertTrue(images().await(url) is ImageState.Ready)
        assertEquals(2, served.requests.get())
    }

    @Test
    fun modelCatalog_categoryModelList_aSecondRefusalShowsThePlaceholderUntilShownAgain() {
        val (url, served) = busy("/busy", retryAfter = "0")
        val images = images()
        assertEquals(ImageState.Unavailable, images.await(url))
        Thread.sleep(100)
        assertEquals(2, served.requests.get())
        images.show(url)
        until { served.requests.get() == 4 }
    }

    @Test
    fun modelCatalog_categoryModelList_theRetryPauseHoldsNoSlotAndEndsWithTheObserver() {
        val refused = (1..6).map { busy("/$it", retryAfter = "3600", status = 503) }
        val images = images()
        val jobs = refused.map { images.show(it.first) }
        until { refused.all { it.second.requests.get() == 1 } }
        assertTrue(images.await(serve("/seventh").first) is ImageState.Ready)
        jobs.forEach { it.cancel() }
        Thread.sleep(200) // the pauses see that nobody is there
        refused.first().second.status = 200
        assertTrue(images.await(refused.first().first) is ImageState.Ready)
        assertEquals(
            2,
            refused
                .first()
                .second.requests
                .get(),
        )
        assertEquals(
            1,
            refused
                .last()
                .second.requests
                .get(),
        )
    }

    @Test
    fun modelCatalog_categoryModelList_aPageThatIsNotAPictureIsNotKept() {
        val (url, _) = serve("/html", Served("<html>sign in</html>".toByteArray()))
        assertEquals(ImageState.Unavailable, images().await(url))
        assertTrue(directory.list().isNullOrEmpty())
    }

    @Test
    fun modelCatalog_categoryModelList_anEmptyOrUndecodableStoredFileIsReplaced() {
        val (url, served) = serve("/one")
        val stored = (images().await(url) as ImageState.Ready).file
        stored.writeBytes(ByteArray(0))
        val images = images()
        assertArrayEquals(picture, (images.await(url) as ImageState.Ready).file.readBytes())
        assertEquals(2, served.requests.get())
        images.discard(url) // the screen could not decode it
        until { !stored.exists() }
    }

    @Test
    fun modelCatalog_categoryModelList_unreferencedPicturesAndLeftoversAreRemoved() {
        val (kept, _) = serve("/kept")
        val (gone, _) = serve("/gone")
        directory.mkdirs()
        val leftover = File(directory, "picture-1.tmp").apply { writeText("half") }
        val images = images()
        val keptFile = (images.await(kept) as ImageState.Ready).file
        val goneFile = (images.await(gone) as ImageState.Ready).file
        assertFalse(leftover.exists())
        runBlocking { inUse.emit(setOf(kept)) }
        until { !goneFile.exists() }
        assertTrue(keptFile.exists())
    }
}
