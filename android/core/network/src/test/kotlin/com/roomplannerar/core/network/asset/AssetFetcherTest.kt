package com.roomplannerar.core.network.asset

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class AssetFetcherTest {
    @Test
    fun modelCatalog_modelIsDownloadedOnFirstSelection_aRedirectIsNotFollowed() {
        val followed = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/moved") { exchange ->
            exchange.responseHeaders.add("Location", "/target")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.createContext("/target") { exchange ->
            followed.incrementAndGet()
            exchange.sendResponseHeaders(200, -1)
            exchange.close()
        }
        server.start()
        try {
            val url = "http://${server.address.hostString}:${server.address.port}/moved"
            val result = runBlocking { AssetFetcher(OkHttpClient()).fetch(url) { it.readBytes() } }
            assertEquals(AssetResult.HttpStatus(302), result)
            assertEquals(0, followed.get())
        } finally {
            server.stop(0)
        }
    }
}
