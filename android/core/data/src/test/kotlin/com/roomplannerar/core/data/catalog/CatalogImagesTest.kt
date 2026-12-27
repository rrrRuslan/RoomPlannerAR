package com.roomplannerar.core.data.catalog

import app.cash.turbine.test
import com.roomplannerar.core.data.connectivity.ReconnectRetryCoordinator
import com.roomplannerar.core.data.launch.FakeForeground
import com.roomplannerar.core.data.launch.FakeMonitor
import com.roomplannerar.core.network.asset.AssetFetcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CatalogImagesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = AssetServer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val monitor = FakeMonitor(true)
    private val picture = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 1, 2)

    @After
    fun close() {
        scope.cancel()
        server.close()
    }

    private fun images() =
        CatalogImages(
            File(folder.root, "catalog-images"),
            AssetFetcher(OkHttpClient()),
            monitor,
            ReconnectRetryCoordinator(monitor, FakeForeground(), scope),
            scope,
            Dispatchers.IO,
        )

    private fun CatalogImages.await(url: String): ImageState =
        runBlocking { withTimeout(5_000) { observe(url).first { it != ImageState.Loading } } }

    /** A port where nothing listens: what a lost connection looks like to the client. */
    private fun unreachable(path: String): String {
        val closed = AssetServer()
        val url = closed.url(path)
        closed.close()
        return url
    }

    @Test
    fun modelCatalog_categoryModelList_previewsOffline() {
        val served = server.serve("/seen", Served(picture))
        val never = server.serve("/never", Served(picture))
        assertArrayEquals(picture, (images().await(server.url("/seen")) as ImageState.Ready).file.readBytes())

        monitor.state.value = false
        val next = images() // a new process
        assertArrayEquals(picture, (next.await(server.url("/seen")) as ImageState.Ready).file.readBytes())
        assertEquals(1, served.requests.get())
        never.status = 500
        assertEquals(ImageState.Unavailable, next.await(server.url("/never")))
    }

    @Test
    fun connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_missingPreviewsLoadAfterTheConnectionReturns() =
        runBlocking {
            monitor.state.value = false
            val images = images()
            val port = java.net.ServerSocket(0).use { it.localPort }
            val url = "http://127.0.0.1:$port/preview"
            var late: com.sun.net.httpserver.HttpServer? = null
            try {
                withTimeout(5_000) {
                    images.observe(url).test {
                        var item = awaitItem()
                        while (item != ImageState.Unavailable) item = awaitItem()
                        late = lateServer(port)
                        monitor.state.value = true
                        item = awaitItem()
                        while (item !is ImageState.Ready) item = awaitItem()
                    }
                }
            } finally {
                late?.stop(0)
            }
        }

    private fun lateServer(port: Int): com.sun.net.httpserver.HttpServer {
        val address = java.net.InetSocketAddress(java.net.InetAddress.getByName("127.0.0.1"), port)
        val server =
            com.sun.net.httpserver.HttpServer
                .create(address, 0)
        server.createContext("/") { exchange ->
            exchange.sendResponseHeaders(200, picture.size.toLong())
            exchange.responseBody.use { it.write(picture) }
        }
        server.start()
        return server
    }

    @Test
    fun connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_nothingFailedSoNothingIsRequestedAgain() {
        val served = server.serve("/seen", Served(picture))
        val images = images()
        images.await(server.url("/seen"))
        monitor.state.value = false
        monitor.state.value = true
        images.await(server.url("/seen"))
        Thread.sleep(100)
        assertEquals(1, served.requests.get())
    }

    @Test
    fun connectivity_failedLoadsAreRetriedAfterTheConnectionIsRestored_sameDataShownOnSeveralScreens() =
        runBlocking {
            val served = server.serve("/shared", Served(picture, holdAt = 2))
            val images = images()
            withTimeout(5_000) {
                images.observe(server.url("/shared")).test {
                    awaitItem()
                    images.observe(server.url("/shared")).test {
                        awaitItem()
                        served.release()
                        var item = awaitItem()
                        while (item !is ImageState.Ready) item = awaitItem()
                    }
                    cancelAndIgnoreRemainingEvents()
                }
            }
            assertEquals(1, served.requests.get())
        }

    @Test
    fun modelCatalog_categoryModelList_aPageThatIsNotAPictureIsNotKept() {
        server.serve("/html", Served("<html>sign in</html>".toByteArray()))
        assertEquals(ImageState.Unavailable, images().await(server.url("/html")))
        assertEquals(ImageState.Unavailable, images().await(unreachable("/x")))
        assertEquals(null, File(folder.root, "catalog-images").list()?.firstOrNull())
    }
}
