package com.roomplannerar.core.data.images

import com.roomplannerar.core.data.catalog.toHex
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
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

private const val DEFAULT_MAX_FILE_BYTES = 8 * 1024 * 1024

/**
 * A poster, preview or icon of the catalog, or an icon of the guide. Anything but [Ready] is shown as the
 * placeholder; [Loading] pulses.
 */
sealed interface ImageState {
    data object Loading : ImageState

    data object Unavailable : ImageState

    data class Ready(
        val file: File,
    ) : ImageState
}

/**
 * How much a [PictureStore] keeps. A picture over [maxFileBytes] is refused. Over [maxTotalBytes] the pictures that
 * were not asked for the longest are deleted. With [imageTypeOnly] the response must also say `image/`.
 */
data class PictureLimits(
    val maxFileBytes: Int = DEFAULT_MAX_FILE_BYTES,
    val maxTotalBytes: Long = Long.MAX_VALUE,
    val imageTypeOnly: Boolean = false,
)

/**
 * Pictures with a stored copy for offline use. The content behind an asset URL never changes (contract, `getAsset`),
 * so a stored file is never requested again. A picture that failed because there was no connection is loaded after
 * the connection returns. [directory] is private and must not be a cache directory.
 *
 * The backend limits the asset requests of one address, so at most [PARALLEL] pictures are requested at once, only
 * those that somebody still observes. After 429 or 503 there is one more attempt, after `Retry-After`.
 */
@Suppress("TooManyFunctions") // one small step each: queue, retry, stored copy, cleanup
class PictureStore(
    private val directory: File,
    private val fetcher: AssetFetcher,
    private val connectivity: ConnectivityMonitor,
    private val retries: ReconnectRetryCoordinator,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
    /** The catalog emits its pictures for fresh documents only: the other stored ones are deleted. */
    inUse: Flow<Set<String>> = emptyFlow(),
    private val limits: PictureLimits = PictureLimits(),
) {
    private val lock = Any()
    private val loading = HashSet<String>()

    /** Observers by URL. */
    private val wanted = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val states = MutableStateFlow<Map<String, ImageState>>(emptyMap())
    private val slots = Semaphore(PARALLEL)
    private var cleaned = false

    init {
        scope.launch(io) { inUse.collect(::keepOnly) }
    }

    /** A new collection (the picture is shown again) retries a picture that is not stored. */
    fun observe(url: String): Flow<ImageState> =
        states
            .map { it[url] ?: ImageState.Loading }
            .onStart {
                count(url, 1)
                scope.launch(io) { load(url) }
            }.onCompletion { count(url, -1) }
            .distinctUntilChanged()

    /** The stored file cannot be decoded: it must not stay for ever. */
    fun discard(url: String) {
        scope.launch(io) {
            fileOf(url).delete()
            set(url, ImageState.Unavailable)
        }
    }

    private fun count(
        url: String,
        change: Int,
    ) = synchronized(lock) {
        val count = (wanted.value[url] ?: 0) + change
        wanted.value = if (count > 0) wanted.value + (url to count) else wanted.value - url
    }

    private class Load {
        /** Set when the url was already given up, so that a newer load is not released by this one. */
        var released = false
    }

    private suspend fun load(url: String) {
        if (!synchronized(lock) { loading.add(url) }) return
        val load = Load()
        val offline =
            try {
                fetchInto(url, load)
            } finally {
                synchronized(lock) { if (!load.released) loading.remove(url) }
            }
        // Registered when the url is free again: the one attempt of this restore may start at once.
        if (offline) retries.markFailed(retryKey(fileOf(url))) { load(url) }
    }

    /** Whether somebody still observes [url]; when nobody does, the url is free for the next observer at once. */
    private fun stillWanted(
        url: String,
        load: Load,
    ): Boolean =
        synchronized(lock) {
            if (url in wanted.value) return true
            loading.remove(url)
            load.released = true
            false
        }

    /** Null when nobody needs the picture any more, at the moment its turn comes. */
    private suspend fun request(
        url: String,
        load: Load,
    ): AssetResult<ByteArray?>? =
        slots.withPermit {
            if (stillWanted(
                    url,
                    load,
                )
            ) {
                fetcher.fetch(url, ::readImage)
            } else {
                null
            }
        }

    /** True when the picture failed because there was no connection. */
    @Suppress("ReturnCount")
    private suspend fun fetchInto(
        url: String,
        load: Load,
    ): Boolean {
        val file = fileOf(url)
        if (file.isFile) {
            if (isStoredPicture(file)) {
                // Only for the eviction by age: without it, the time tells one download from the next.
                if (limits.maxTotalBytes != Long.MAX_VALUE) file.setLastModified(System.currentTimeMillis())
                set(url, ImageState.Ready(file))
                return false
            }
            file.delete()
        }
        set(url, ImageState.Loading)
        var result = request(url, load) ?: return false
        val refused = result as? AssetResult.HttpStatus
        if (refused != null && refused.code in BUSY) {
            // Outside the queue: the pause holds no slot, and ends when the picture is not needed.
            withTimeoutOrNull(pauseMillis(refused.retryAfter)) { wanted.first { url !in it } }
            if (!stillWanted(url, load)) return false
            result = request(url, load) ?: return false
        }
        val ok = result as? AssetResult.Ok
        val bytes = ok?.value?.takeIf { !limits.imageTypeOnly || ok.contentType?.startsWith("image/") == true }
        if (bytes != null && write(file, bytes)) {
            evict(keep = file)
            set(url, ImageState.Ready(file))
            retries.markSucceeded(retryKey(file))
            return false
        }
        set(url, ImageState.Unavailable)
        // The socket error often arrives before the network event: wait briefly for the state change.
        return result is AssetResult.Network &&
            withTimeoutOrNull(STATE_WAIT_MILLIS) { connectivity.isOnline.first { !it } } != null
    }

    /** Two stores may hold the same URL: each retries its own copy. */
    private fun retryKey(file: File) = "image:${directory.name}/${file.name}"

    private fun pauseMillis(retryAfter: String?): Long =
        (retryAfter?.trim()?.toLongOrNull() ?: DEFAULT_PAUSE_SECONDS).coerceIn(0, MAX_PAUSE_SECONDS) * MILLIS

    private fun set(
        url: String,
        state: ImageState,
    ) = states.update { it + (url to state) }

    private fun fileOf(url: String) =
        File(directory, MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).toHex())

    /** Null when the response is not a PNG, JPEG or WebP of a reasonable size: it must not be kept for ever. */
    private fun readImage(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (out.size() + count > limits.maxFileBytes) return null
            out.write(buffer, 0, count)
        }
        return out.toByteArray().takeIf { looksLikeImage(it, it.size) }
    }

    private fun isStoredPicture(file: File): Boolean =
        try {
            val head = ByteArray(HEAD)
            val count = file.inputStream().use { it.read(head) }
            looksLikeImage(head, count)
        } catch (
            @Suppress("SwallowedException") failure: IOException,
        ) {
            false
        }

    private fun looksLikeImage(
        bytes: ByteArray,
        size: Int,
    ): Boolean {
        val head = String(bytes, 0, size.coerceIn(0, HEAD), Charsets.ISO_8859_1)
        return head.startsWith("\u0089PNG") ||
            head.startsWith("\u00FF\u00D8\u00FF") ||
            (head.startsWith("RIFF") && head.endsWith("WEBP"))
    }

    private fun write(
        file: File,
        bytes: ByteArray,
    ): Boolean {
        var temporary: File? = null
        return try {
            clean()
            directory.mkdirs()
            val target = File.createTempFile("picture-", TEMP_SUFFIX, directory).also { temporary = it }
            FileOutputStream(target).use {
                it.write(bytes)
                it.fd.sync() // a published file is complete also after a power loss
            }
            target.renameTo(file)
        } catch (
            @Suppress("SwallowedException") failure: IOException,
        ) {
            false
        } finally {
            temporary?.delete() // nothing is left after a rename
        }
    }

    /** Leftovers of a killed process, once, before this process writes its first temporary file. */
    @Synchronized
    private fun clean() {
        if (cleaned) return
        cleaned = true
        directory.listFiles { file -> file.name.endsWith(TEMP_SUFFIX) }?.forEach { it.delete() }
    }

    @Synchronized
    private fun evict(keep: File) {
        if (limits.maxTotalBytes == Long.MAX_VALUE) return
        val stored = directory.listFiles().orEmpty().filterNot { it.name.endsWith(TEMP_SUFFIX) }
        var total = stored.sumOf { it.length() }
        val gone = HashSet<String>()
        stored.filterNot { it.name == keep.name }.sortedBy { it.lastModified() }.forEach { file ->
            val length = file.length()
            if (total > limits.maxTotalBytes && file.delete()) {
                total -= length
                gone += file.name
            }
        }
        if (gone.isNotEmpty()) states.update { now -> now.filterKeys { fileOf(it).name !in gone } }
    }

    private suspend fun keepOnly(urls: Set<String>) =
        withContext(io) {
            clean()
            val names = urls.mapTo(HashSet()) { fileOf(it).name }
            directory
                .listFiles()
                .orEmpty()
                .filter { it.name !in names && !it.name.endsWith(TEMP_SUFFIX) }
                .forEach { it.delete() }
            states.update { now -> now.filterKeys { it in urls || now[it] !is ImageState.Ready } }
        }

    private companion object {
        const val PARALLEL = 6
        val BUSY = setOf(429, 503)
        const val DEFAULT_PAUSE_SECONDS = 1L
        const val MAX_PAUSE_SECONDS = 60L
        const val MILLIS = 1_000L
        const val TEMP_SUFFIX = ".tmp"
        const val BUFFER_SIZE = 16 * 1024
        const val HEAD = 12
        const val STATE_WAIT_MILLIS = 1_000L
    }
}
