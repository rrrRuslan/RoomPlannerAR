package com.roomplannerar.core.network.launch

import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.zip.GZIPOutputStream
import kotlin.concurrent.thread

private const val CRLF = "\r\n"
private const val Q = "\""

private fun quoted(text: String) = Q + text + Q

class LaunchTransportTest {
    private var lastIfNoneMatch: String? = null
    private var requestCount = 0

    private fun transport(respond: (Interceptor.Chain) -> Response): LaunchTransport {
        val client =
            OkHttpClient
                .Builder()
                .addInterceptor(
                    Interceptor { chain ->
                        requestCount++
                        lastIfNoneMatch = chain.request().header("If-None-Match")
                        respond(chain)
                    },
                ).build()
        return OkHttpLaunchTransport(client, "https://api.test/")
    }

    private fun Interceptor.Chain.reply(
        code: Int,
        body: ByteArray = ByteArray(0),
        vararg headers: Pair<String, String>,
    ): Response =
        Response
            .Builder()
            .request(request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("m")
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    private fun fetch(
        part: LaunchPart,
        etag: String? = null,
        respond: (Interceptor.Chain) -> Response,
    ) = runBlocking { transport(respond).fetch(part, etag) }

    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_okReturnsBodyAndEtagAndSendsIfNoneMatch() {
        val body = """{"models":[]}""".toByteArray()
        val result = fetch(LaunchPart.Models, "\"old\"") { it.reply(200, body, "ETag" to "\"v1\"") }
        result as TransportResult.Ok
        assertArrayEquals(body, result.body)
        assertEquals("\"v1\"", result.etag)
        assertEquals("\"old\"", lastIfNoneMatch)
        assertEquals(1, requestCount)
    }

    @Test
    fun appLaunch_launchDataCache_notModifiedAndStatusesAreReported() {
        assertEquals(TransportResult.NotModified, fetch(LaunchPart.Tags) { it.reply(304) })
        val failed = fetch(LaunchPart.Tags) { it.reply(429, headers = arrayOf("Retry-After" to "30")) }
        assertEquals(TransportResult.Failed(TransportFailure.HttpStatus, 429, "30"), failed)
    }

    @Test
    fun appLaunch_launchDataCache_unusableEtagIsStoredAsNone() {
        val long = "\"" + "a".repeat(300) + "\""
        val result = fetch(LaunchPart.Guide) { it.reply(200, "{}".toByteArray(), "ETag" to long) }
        assertNull((result as TransportResult.Ok).etag)
        assertNull(sanitizeEtag(""))
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_oversizedResponseIsInvalid() {
        assertTrue(fetch(LaunchPart.Models) { it.reply(200, ByteArray(MAX_BODY_BYTES)) } is TransportResult.Ok)
        val over = fetch(LaunchPart.Models) { it.reply(200, ByteArray(MAX_BODY_BYTES + 1)) }
        assertEquals(TransportResult.Failed(TransportFailure.Oversize), over)
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_gzipResponseOverTheLimitAfterUnpackingIsInvalid() {
        val packed =
            ByteArrayOutputStream().also {
                GZIPOutputStream(it).use { gz ->
                    gz.write(
                        ByteArray(MAX_BODY_BYTES + 1),
                    )
                }
            }
        assertTrue(packed.size() < MAX_BODY_BYTES / 100) // small on the wire
        // A real socket: OkHttp unpacks the body itself only when the response comes from the network.
        val result =
            ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
                val worker =
                    thread {
                        server.accept().use { socket ->
                            socket.getInputStream().bufferedReader().readLine()
                            socket.getOutputStream().apply {
                                val head =
                                    listOf(
                                        "HTTP/1.1 200 OK",
                                        "Content-Encoding: gzip",
                                        "Content-Type: application/json",
                                        "Content-Length: ${packed.size()}",
                                        "Connection: close",
                                    ).joinToString(CRLF, postfix = CRLF + CRLF)
                                write(head.toByteArray())
                                write(packed.toByteArray())
                                flush()
                            }
                        }
                    }
                val transport = OkHttpLaunchTransport(OkHttpClient(), "http://127.0.0.1:${server.localPort}/")
                runBlocking { transport.fetch(LaunchPart.Models, null) }.also { worker.join() }
            }
        assertEquals(TransportResult.Failed(TransportFailure.Oversize), result)
    }

    @Test
    fun appLaunch_launchDataPartsAreValidatedIndependently_declaredOversizeIsNotRead() {
        val result =
            fetch(LaunchPart.Models) {
                it.reply(200, ByteArray(10), "Content-Length" to "${MAX_BODY_BYTES + 1}")
            }
        assertEquals(TransportResult.Failed(TransportFailure.Oversize), result)
    }

    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_connectionFailureIsNetworkAndNotRetried() {
        val result = fetch(LaunchPart.Menu) { throw IOException("secret detail") }
        assertEquals(TransportResult.Failed(TransportFailure.Network), result)
        assertEquals(1, requestCount)
    }

    @Test
    fun appLaunch_launchDataCache_etagWithNonAsciiOrControlCharactersIsNone() {
        assertNull(sanitizeEtag("\"\u00e9\""))
        assertNull(sanitizeEtag("\"a\u0001b\""))
        assertNull(sanitizeEtag(quoted("a${'\n'}b")))
        assertNull(sanitizeEtag("\"a\u007fb\""))
        assertEquals("W/\"abc 123\"", sanitizeEtag("W/\"abc 123\""))
    }

    @Test
    fun appLaunch_launchDataIsLoadedOncePerColdStart_fetchWithAnUnsendableEtagDoesNotThrowAndSendsNone() {
        listOf("\"\u00e9\"", "\"a\u0001b\"", quoted("a${'\n'}b")).forEach { bad ->
            val result = fetch(LaunchPart.Models, bad) { it.reply(200, """{"models":[]}""".toByteArray()) }
            assertTrue(result is TransportResult.Ok)
            assertNull(lastIfNoneMatch)
        }
    }
}
