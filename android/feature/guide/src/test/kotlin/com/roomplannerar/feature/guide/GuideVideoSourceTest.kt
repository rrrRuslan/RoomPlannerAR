package com.roomplannerar.feature.guide

import android.app.Application
import android.net.Uri
import android.os.Looper
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.test.core.app.ApplicationProvider
import com.roomplannerar.feature.guide.player.Media3VideoPlayer
import com.roomplannerar.feature.guide.player.VideoEvent
import com.roomplannerar.feature.guide.player.guideDataSource
import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** The real source of the video against a server on the loopback interface (ADR-002, files by URL). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class GuideVideoSourceTest {
    private val followed = CopyOnWriteArrayList<String>()
    private val ranges = CopyOnWriteArrayList<String?>()
    private val refused = AtomicInteger()
    private val dropped = AtomicInteger()
    private val server =
        HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
            createContext("/moved") { exchange ->
                exchange.responseHeaders.add("Location", "/target")
                exchange.sendResponseHeaders(302, -1)
                exchange.close()
            }
            createContext("/target") { exchange ->
                followed += exchange.requestURI.path
                exchange.sendResponseHeaders(200, 1)
                exchange.responseBody.use { it.write(1) }
            }
            createContext("/video") { exchange ->
                ranges += exchange.requestHeaders.getFirst("Range")
                exchange.responseHeaders.add("Content-Range", "bytes 100-199/200")
                exchange.sendResponseHeaders(206, 100)
                exchange.responseBody.use { it.write(ByteArray(100)) }
            }
            createContext("/missing") { exchange ->
                refused.incrementAndGet()
                exchange.sendResponseHeaders(404, -1)
                exchange.close()
            }
            createContext("/busy") { exchange ->
                refused.incrementAndGet()
                exchange.sendResponseHeaders(503, -1)
                exchange.close()
            }
            createContext("/dropped") { exchange ->
                dropped.incrementAndGet()
                exchange.close() // no answer at all
            }
            start()
        }

    private fun url(path: String) = "http://${server.address.hostString}:${server.address.port}$path"

    @After
    fun stop() = server.stop(0)

    @Test
    fun userGuide_guideVideoLoadFailures_aRedirectIsNotFollowed() {
        val source = guideDataSource(OkHttpClient()).createDataSource()

        val failure =
            assertThrows(HttpDataSource.InvalidResponseCodeException::class.java) {
                source.open(DataSpec(Uri.parse(url("/moved"))))
            }

        assertEquals(302, failure.responseCode)
        assertTrue(followed.isEmpty())
    }

    @Test
    fun userGuide_guideVideoPlayback_oneRangeFromThePosition() {
        val source = guideDataSource(OkHttpClient()).createDataSource()
        assertEquals(
            100,
            source.open(
                DataSpec
                    .Builder()
                    .setUri(url("/video"))
                    .setPosition(100)
                    .build(),
            ),
        )
        source.close()
        assertEquals(listOf("bytes=100-"), ranges.toList())
    }

    /** Plays [path] until the player gives up. */
    private fun failureOf(path: String): VideoEvent.Failed {
        val player = Media3VideoPlayer(ApplicationProvider.getApplicationContext(), guideDataSource(OkHttpClient()))
        val events = mutableListOf<VideoEvent>()
        player.listener = { events += it }

        player.load(url(path), 0, play = false)
        val deadline = System.currentTimeMillis() + 20_000
        // The loading runs on threads of the player; its reports and retries wait for the main looper.
        while (events.none { it is VideoEvent.Failed } && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
            Thread.sleep(20)
        }
        player.release()
        return events.filterIsInstance<VideoEvent.Failed>().single()
    }

    @Test
    fun userGuide_guideVideoLoadFailures_aRedirectEndsInTheFailureOfThePlayer() {
        assertTrue(failureOf("/moved").refused)
        assertTrue(followed.isEmpty())
    }

    @Test
    fun userGuide_guideVideoLoadFailures_aMissingVideoIsAskedOnce() {
        assertTrue(failureOf("/missing").refused)
        assertEquals(1, refused.get())
    }

    @Test
    fun userGuide_guideVideoLoadFailures_aBusyServerIsAskedOnce() {
        assertTrue(failureOf("/busy").refused)
        assertEquals(1, refused.get())
    }

    @Test
    fun userGuide_guideVideoLoadFailures_aBrokenConnectionIsTriedAgain() {
        assertFalse(failureOf("/dropped").refused)
        assertTrue(dropped.get().toString(), dropped.get() > 1)
    }

    @Test
    fun userGuide_guideFullScreenVideo_aSeekOfTheLibraryControlsIsReported() {
        val player = Media3VideoPlayer(ApplicationProvider.getApplicationContext(), guideDataSource(OkHttpClient()))
        val events = mutableListOf<VideoEvent>()
        player.listener = { events += it }
        player.load(url("/video"), 0, play = false)

        player.exo.seekTo(5_000) // as the seek bar does
        shadowOf(Looper.getMainLooper()).idle()
        player.release()

        assertTrue(events.toString(), VideoEvent.Seeked in events)
    }
}
