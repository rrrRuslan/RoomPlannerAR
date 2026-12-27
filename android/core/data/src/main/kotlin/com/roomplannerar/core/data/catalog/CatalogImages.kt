package com.roomplannerar.core.data.catalog

import com.roomplannerar.core.data.connectivity.ApplicationScope
import com.roomplannerar.core.data.connectivity.ConnectivityMonitor
import com.roomplannerar.core.data.connectivity.ReconnectRetryCoordinator
import com.roomplannerar.core.data.launch.IoDispatcher
import com.roomplannerar.core.network.asset.AssetFetcher
import com.roomplannerar.core.network.asset.AssetResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/** A poster, preview or icon. Anything but [Ready] is shown as the placeholder; [Loading] pulses. */
sealed interface ImageState {
    data object Loading : ImageState

    data object Unavailable : ImageState

    data class Ready(
        val file: File,
    ) : ImageState
}

/**
 * Pictures with a stored copy for offline use. The content behind an asset URL never changes (contract, `getAsset`),
 * so a stored file is never requested again. A picture that failed because there was no connection is loaded after
 * the connection returns. [directory] is private and must not be a cache directory.
 */
class CatalogImages(
    private val directory: File,
    private val fetcher: AssetFetcher,
    private val connectivity: ConnectivityMonitor,
    private val retries: ReconnectRetryCoordinator,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val lock = Any()
    private val loading = HashSet<String>()
    private val states = MutableStateFlow<Map<String, ImageState>>(emptyMap())

    /** A new collection (the picture is shown again) retries a picture that is not stored. */
    fun observe(url: String): Flow<ImageState> =
        states
            .map { it[url] ?: ImageState.Loading }
            .onStart { scope.launch(io) { load(url) } }
            .distinctUntilChanged()

    private suspend fun load(url: String) {
        if (!synchronized(lock) { loading.add(url) }) return
        val name = sha256(url)
        val offline =
            try {
                fetchInto(url, File(directory, name))
            } finally {
                synchronized(lock) { loading.remove(url) }
            }
        // Registered when the url is free again: the one attempt of this restore may start at once.
        if (offline) retries.markFailed("image:$name") { load(url) }
    }

    /** True when the picture failed because there was no connection. */
    @Suppress("ReturnCount")
    private suspend fun fetchInto(
        url: String,
        file: File,
    ): Boolean {
        if (withContext(io) { file.isFile }) {
            set(url, ImageState.Ready(file))
            return false
        }
        set(url, ImageState.Loading)
        val result = fetcher.fetch(url, ::readImage)
        val bytes = (result as? AssetResult.Ok)?.value
        if (bytes != null && withContext(io) { write(file, bytes) }) {
            set(url, ImageState.Ready(file))
            retries.markSucceeded("image:${file.name}")
            return false
        }
        set(url, ImageState.Unavailable)
        // The socket error often arrives before the network event: wait briefly for the state change.
        return result == AssetResult.Network &&
            withTimeoutOrNull(STATE_WAIT_MILLIS) { connectivity.isOnline.first { !it } } != null
    }

    private fun set(
        url: String,
        state: ImageState,
    ) = states.update { it + (url to state) }

    /** Null when the response is not a PNG, JPEG or WebP of a reasonable size: it must not be kept for ever. */
    private fun readImage(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (out.size() + count > MAX_IMAGE_BYTES) return null
            out.write(buffer, 0, count)
        }
        return out.toByteArray().takeIf(::looksLikeImage)
    }

    private fun looksLikeImage(bytes: ByteArray): Boolean {
        val head = String(bytes, 0, minOf(bytes.size, HEAD), Charsets.ISO_8859_1)
        return head.startsWith("\u0089PNG") ||
            head.startsWith("\u00FF\u00D8\u00FF") ||
            (head.startsWith("RIFF") && head.endsWith("WEBP"))
    }

    private fun write(
        file: File,
        bytes: ByteArray,
    ): Boolean =
        try {
            directory.mkdirs()
            val temporary = File(directory, "${file.name}.tmp")
            temporary.writeBytes(bytes)
            temporary.renameTo(file).also { if (!it) temporary.delete() }
        } catch (
            @Suppress("SwallowedException") failure: IOException,
        ) {
            false
        }

    private fun sha256(text: String): String =
        MessageDigest
            .getInstance("SHA-256")
            .digest(text.toByteArray())
            .joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }

    private companion object {
        const val BUFFER_SIZE = 16 * 1024
        const val MAX_IMAGE_BYTES = 8 * 1024 * 1024
        const val HEAD = 12
        const val STATE_WAIT_MILLIS = 1_000L
    }
}
