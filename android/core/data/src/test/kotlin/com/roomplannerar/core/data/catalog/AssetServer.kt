package com.roomplannerar.core.data.catalog

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** A valid GLB header followed by [size] minus 12 bytes that depend on [seed]. */
internal fun glb(
    seed: Int,
    size: Int = 200_000,
): ByteArray =
    ByteBuffer
        .allocate(size)
        .order(ByteOrder.LITTLE_ENDIAN)
        .putInt(0x46546C67)
        .putInt(2)
        .putInt(size)
        .put(ByteArray(size - 12) { (it + seed).toByte() })
        .array()

/** Stands for the 3D check of `core:ar`: a file that starts like [glb] is a model. */
internal val glbInspector =
    ModelFileInspector { file ->
        val magic = file.inputStream().use { it.readNBytes(4) }
        if (magic.contentEquals("glTF".toByteArray())) ModelInspection.Ready else ModelInspection.Damaged
    }

internal fun sha256(bytes: ByteArray) =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }

/** One file of the local server. */
internal class Served(
    var body: ByteArray,
    var status: Int = 200,
    /** The body is sent up to here and then waits for [release]. */
    var holdAt: Int? = null,
    /** The connection ends at [holdAt] instead of sending the rest. */
    var breakAfterHold: Boolean = false,
    var chunked: Boolean = false,
    var headers: Map<String, String> = emptyMap(),
    /** The statuses of the first requests; [status] after them. */
    var statuses: List<Int> = emptyList(),
) {
    val gate = CountDownLatch(1)
    val requests = AtomicInteger()

    fun release() = gate.countDown()
}

/** A real HTTP server on the loopback interface. */
internal class AssetServer : AutoCloseable {
    private val files = ConcurrentHashMap<String, Served>()
    private val threads = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)

    init {
        server.executor = threads
        server.createContext("/") { handle(it) }
        server.start()
    }

    fun url(path: String) = "http://${server.address.hostString}:${server.address.port}$path"

    fun serve(
        path: String,
        file: Served,
    ): Served = file.also { files[path] = it }

    @Suppress("ReturnCount")
    private fun handle(exchange: HttpExchange) {
        val file = files[exchange.requestURI.path]
        try {
            if (file == null) {
                exchange.sendResponseHeaders(404, -1)
                return
            }
            val number = file.requests.getAndIncrement()
            val status = file.statuses.getOrNull(number) ?: file.status
            file.headers.forEach { (name, value) -> exchange.responseHeaders.add(name, value) }
            if (status != 200) {
                exchange.sendResponseHeaders(status, -1)
                return
            }
            exchange.sendResponseHeaders(200, if (file.chunked) 0 else file.body.size.toLong())
            val out = exchange.responseBody
            val hold = file.holdAt
            if (hold != null) {
                out.write(file.body, 0, hold)
                out.flush()
                file.gate.await(10, TimeUnit.SECONDS)
                if (file.breakAfterHold) return
                out.write(file.body, hold, file.body.size - hold)
            } else {
                out.write(file.body)
            }
        } catch (
            @Suppress("SwallowedException") gone: IOException,
        ) {
            // The client cancelled.
        } finally {
            exchange.close()
        }
    }

    override fun close() {
        files.values.forEach { it.release() }
        server.stop(0)
        threads.shutdownNow()
    }
}
