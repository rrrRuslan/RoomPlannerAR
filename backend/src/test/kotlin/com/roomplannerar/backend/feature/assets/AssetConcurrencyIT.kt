package com.roomplannerar.backend.feature.assets

import com.roomplannerar.backend.common.ratelimit.ConcurrencyLimiter
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.TestPropertySource
import java.net.InetSocketAddress
import java.net.Socket
import java.time.Duration

private const val PER_CLIENT = 2
private const val TOTAL = 3

/** Файл, більший за буфери сокетів: сервер блокується на записі, доки клієнт не читає. */
private const val LARGE_BYTES = 32 * 1024 * 1024

@ExtendWith(OutputCaptureExtension::class)
@TestPropertySource(
    properties = [
        "api.rate-limit.trusted-proxies=127.0.0.1/32,::1/128",
        "api.rate-limit.assets-max-concurrent-per-client=$PER_CLIENT",
        "api.rate-limit.assets-max-concurrent=$TOTAL",
        "server.tomcat.threads.max=8",
    ],
)
class AssetConcurrencyIT : AssetApiTestBase() {
    @LocalServerPort
    private var port = 0

    @Autowired lateinit var limiter: ConcurrencyLimiter

    private val stalled = mutableListOf<Socket>()
    private val first = "X-Forwarded-For" to "203.0.113.1"
    private val second = "X-Forwarded-For" to "203.0.113.2"
    private val third = "X-Forwarded-For" to "203.0.113.3"

    @AfterEach
    fun closeSockets() {
        stalled.forEach(Socket::close)
        stalled.clear()
        awaitReleased()
    }

    @Test
    fun `modelCatalog_modelDownloadFailuresAreReported_slowReadersDoNotStarveTheApi`(output: CapturedOutput) {
        repeat(PER_CLIENT) { stall(first) }

        val perClient = fetch(large.path, first)
        perClient.status shouldBe 429
        perClient.header("Retry-After") shouldBe "5"
        assertAssetContract(perClient)

        // Відмова першому клієнту не зайняла спільного місця: другий його отримує.
        stall(second)
        limiter.active() shouldBe TOTAL

        val shared = fetch(large.path, third)
        shared.status shouldBe 503
        shared.header("Retry-After") shouldBe "5"
        assertAssetContract(shared)

        get("/api/v1/client-config").statusCode.value() shouldBe 200
        rest.getForEntity("/actuator/health", String::class.java).statusCode.value() shouldBe 200

        stalled.forEach(Socket::close)
        awaitReleased()

        fetch(large.path, first).body.size shouldBe LARGE_BYTES
        output.out shouldNotContain "\"level\":\"ERROR\""
    }

    @Test
    fun `modelCatalog_modelDownloadFailuresAreReported_everyOutcomeReleasesTheSlot`() {
        val etag = "\"${large.sha256}\""

        repeat(PER_CLIENT + 2) {
            fetch(large.path, first, "If-None-Match" to etag).status shouldBe 304
            awaitReleased()
            fetch("/api/v1/assets/unknown", first).status shouldBe 404
            awaitReleased()
            fetch(large.path, first, "Range" to "bytes=$LARGE_BYTES-").status shouldBe 416
            awaitReleased()
        }
    }

    /** Просить файл і читає лише статус: місце вже зайняте, а решта тіла лишається на сервері. */
    private fun stall(client: Pair<String, String>) {
        val socket = Socket()
        stalled += socket
        socket.receiveBufferSize = 4096
        socket.soTimeout = 5000
        socket.connect(InetSocketAddress("localhost", port))
        val request = "GET ${large.path} HTTP/1.1\r\nHost: localhost\r\n${client.first}: ${client.second}\r\n\r\n"
        socket.getOutputStream().write(request.toByteArray())
        String(socket.getInputStream().readNBytes(STATUS.length)) shouldBe STATUS
    }

    private fun awaitReleased() {
        await().atMost(Duration.ofSeconds(5)).until { limiter.active() == 0 && limiter.trackedKeys() == 0 }
    }

    companion object {
        private const val STATUS = "HTTP/1.1 200"
        private val large =
            FixtureFile("00000000-0000-5000-8000-000000000099", ByteArray(LARGE_BYTES), "glb", "model/gltf-binary")
        private val fixture = CatalogFixture().apply { reset(android = large) }

        @DynamicPropertySource
        @JvmStatic
        fun properties(registry: DynamicPropertyRegistry) = fixture.register(registry)
    }
}
