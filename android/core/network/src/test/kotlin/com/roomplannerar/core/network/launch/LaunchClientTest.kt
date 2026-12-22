package com.roomplannerar.core.network.launch

import com.roomplannerar.core.network.di.launchClient
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** The client built by `NetworkModule.provideLaunchTransport`, against a real local server. */
class LaunchClientTest {
    private lateinit var server: HttpServer
    private val requests = AtomicInteger()
    private val redirectedRequests = AtomicInteger()
    private val requestArrived = CountDownLatch(1)
    private val release = CountDownLatch(1)

    private fun baseUrl() = "http://localhost:${server.address.port}/"

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/api/v1/guide") { exchange ->
            requests.incrementAndGet()
            exchange.responseHeaders.add("Location", "/redirected")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.createContext("/redirected") { exchange ->
            redirectedRequests.incrementAndGet()
            exchange.sendResponseHeaders(200, -1)
            exchange.close()
        }
        server.createContext("/api/v1/catalog/models") { exchange ->
            requestArrived.countDown()
            release.await(10, TimeUnit.SECONDS)
            exchange.close()
        }
        server.createContext("/api/v1/catalog/menu") { exchange ->
            // Promises 1000 bytes, sends 10 and drops the connection.
            exchange.sendResponseHeaders(200, 1000)
            runCatching {
                exchange.responseBody.write(ByteArray(10))
                exchange.responseBody.flush()
            }
            exchange.close()
        }
        server.start()
    }

    @After
    fun tearDown() {
        release.countDown()
        server.stop(0)
    }

    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_redirectIsAnHttpStatusWithoutASecondRequest() {
        val transport = OkHttpLaunchTransport(launchClient(OkHttpClient()), baseUrl())
        val result = runBlocking { transport.fetch(LaunchPart.Guide, null) }
        result as TransportResult.Failed
        assertEquals(TransportFailure.HttpStatus, result.failure)
        assertEquals(302, result.status)
        assertEquals(1, requests.get())
        assertEquals(0, redirectedRequests.get())
    }

    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_cancellingTheCoroutineCancelsTheCall() {
        var call: Call? = null
        val client = launchClient(OkHttpClient())
        val transport = OkHttpLaunchTransport({ request -> client.newCall(request).also { call = it } }, baseUrl())
        runBlocking {
            val job = async(start = CoroutineStart.UNDISPATCHED) { transport.fetch(LaunchPart.Models, null) }
            assertTrue(requestArrived.await(5, TimeUnit.SECONDS))
            job.cancelAndJoin()
            withTimeout(5_000) { assertTrue(call!!.isCanceled()) }
        }
    }

    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_truncatedBodyIsANetworkFailure() {
        val transport = OkHttpLaunchTransport(launchClient(OkHttpClient()), baseUrl())
        val result = runBlocking { transport.fetch(LaunchPart.Menu, null) }
        result as TransportResult.Failed
        assertEquals(TransportFailure.Network, result.failure)
    }
}
