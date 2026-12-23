package com.roomplannerar.feature.gallery

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val PREVIEW_CACHE_BYTES = 16 * 1024 * 1024

/** Reads a preview file, scaled down towards [load]'s width; null when the file is missing or unreadable. */
internal fun interface PreviewLoader {
    suspend fun load(
        path: String,
        widthPx: Int,
    ): ImageBitmap?

    /** A picture that is already in memory, so that a card scrolled back into view does not blink. */
    fun cached(
        path: String,
        widthPx: Int,
    ): ImageBitmap? = null
}

/** Keeps the last decoded pictures in memory; a file that was written again is read again. */
internal class FilePreviewLoader(
    cacheBytes: Int = PREVIEW_CACHE_BYTES,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val decode: (String, BitmapFactory.Options) -> Bitmap? = { path, options ->
        BitmapFactory.decodeFile(path, options)
    },
) : PreviewLoader {
    private data class Key(
        val path: String,
        val widthPx: Int,
        val modified: Long,
    )

    private val cache =
        object : LruCache<Key, Bitmap>(cacheBytes) {
            override fun sizeOf(
                key: Key,
                value: Bitmap,
            ): Int = value.allocationByteCount
        }

    override suspend fun load(
        path: String,
        widthPx: Int,
    ): ImageBitmap? =
        withContext(io) {
            val key = key(path, widthPx)
            val bitmap = cache.get(key) ?: decodeScaled(path, widthPx)?.also { cache.put(key, it) }
            bitmap?.asImageBitmap()
        }

    // Only asks the file system for the modification time, so it is called during composition.
    override fun cached(
        path: String,
        widthPx: Int,
    ): ImageBitmap? = cache.get(key(path, widthPx))?.asImageBitmap()

    private fun key(
        path: String,
        widthPx: Int,
    ) = Key(path, widthPx, File(path).lastModified())

    /** A picture that does not fit into memory is shown as the placeholder, like a damaged file. */
    private fun decodeScaled(
        path: String,
        widthPx: Int,
    ): Bitmap? =
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            decode(path, bounds)
            val options = BitmapFactory.Options()
            options.inSampleSize = (bounds.outWidth / widthPx.coerceAtLeast(1)).coerceAtLeast(1)
            decode(path, options)
        } catch (
            @Suppress("SwallowedException") error: OutOfMemoryError,
        ) {
            cache.evictAll()
            null
        }
}

internal val LocalPreviewLoader = staticCompositionLocalOf<PreviewLoader> { sharedPreviewLoader }

private val sharedPreviewLoader = FilePreviewLoader()
