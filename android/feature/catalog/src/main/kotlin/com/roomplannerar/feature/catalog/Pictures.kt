package com.roomplannerar.feature.catalog

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.data.catalog.CatalogImages
import com.roomplannerar.core.data.catalog.ImageState
import com.roomplannerar.core.ui.banner.rememberReduceMotion
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

private const val PICTURE_CACHE_BYTES = 24 * 1024 * 1024
private const val PULSE_MILLIS = 600

/** Where the files of the pictures come from: [CatalogImages] in the app. */
internal interface PictureSource {
    fun observe(url: String): Flow<ImageState>

    fun discard(url: String)
}

internal fun CatalogImages.asPictureSource(): PictureSource =
    object : PictureSource {
        override fun observe(url: String) = this@asPictureSource.observe(url)

        override fun discard(url: String) = this@asPictureSource.discard(url)
    }

/** Previews and tests without a source show the placeholder. */
private object NoPictures : PictureSource {
    override fun observe(url: String): Flow<ImageState> = flowOf(ImageState.Unavailable)

    override fun discard(url: String) = Unit
}

internal sealed interface Picture {
    data object Loading : Picture

    data object Missing : Picture

    data class Shown(
        val bitmap: ImageBitmap,
    ) : Picture
}

private class Cached(
    val bitmap: Bitmap,
    /** The width it was decoded for: a wider frame decodes the file again. */
    val widthPx: Int,
)

/** One for the process, by URL: a picture is there for the first frame, before its frame is measured. */
private val cache =
    object : LruCache<String, Cached>(
        maxOf(PICTURE_CACHE_BYTES.toLong(), Runtime.getRuntime().maxMemory() / MEMORY_SHARE).toInt(),
    ) {
        override fun sizeOf(
            key: String,
            value: Cached,
        ): Int = value.bitmap.allocationByteCount
    }

/** The files that could not be decoded, by URL: the time of the first one, or [BROKEN] after the second. */
private val failures = ConcurrentHashMap<String, Long>()
private const val BROKEN = -1L
private const val MEMORY_SHARE = 8

/**
 * Decodes picture files off the main thread, scaled down towards the width of the frame, and keeps the last ones in
 * memory. The content behind an asset URL never changes, so the URL is the key.
 */
internal class PictureLoader(
    val source: PictureSource,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Memory only, so that a card scrolled back into view does not blink. */
    fun cached(url: String): ImageBitmap? = cache.get(url)?.bitmap?.asImageBitmap()

    /** Downloaded again once and still not a picture: only the placeholder from now on. */
    fun isBroken(url: String): Boolean = failures[url] == BROKEN

    /**
     * Null when there is nothing to show. A file that cannot be decoded is discarded, so that the next appearance
     * downloads it again; this is done for one such download only.
     */
    suspend fun decode(
        url: String,
        file: File,
        widthPx: Int,
    ): ImageBitmap? =
        withContext(io) {
            val kept = cache.get(url)?.takeIf { it.widthPx >= widthPx }?.bitmap
            val bitmap = kept ?: decodeScaled(url, file, widthPx)?.also { cache.put(url, Cached(it, widthPx)) }
            bitmap?.asImageBitmap()
        }

    private fun reject(
        url: String,
        file: File,
    ) {
        // Gone already: another card of the same picture has discarded it.
        val downloaded = file.lastModified()
        if (downloaded == 0L) return
        val first = failures.putIfAbsent(url, downloaded)
        if (first != null && first != downloaded) failures[url] = BROKEN
        source.discard(url)
    }

    private fun decodeScaled(
        url: String,
        file: File,
        widthPx: Int,
    ): Bitmap? =
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                reject(url, file)
                null
            } else {
                val options = scaledTo(bounds.outWidth, widthPx.coerceAtLeast(1))
                BitmapFactory.decodeFile(file.path, options).also { if (it == null) reject(url, file) }
            }
        } catch (
            @Suppress("SwallowedException") error: OutOfMemoryError,
        ) {
            cache.evictAll()
            null
        }
}

/** Down to the width of the frame, never up: by halves first, the rest by density. */
private fun scaledTo(
    width: Int,
    widthPx: Int,
): BitmapFactory.Options {
    val options = BitmapFactory.Options()
    var sample = 1
    while (width / (sample * 2) >= widthPx) sample *= 2
    options.inSampleSize = sample
    if (width / sample > widthPx) {
        options.inDensity = width / sample
        options.inTargetDensity = widthPx
    }
    return options
}

internal val LocalPictureLoader = staticCompositionLocalOf { PictureLoader(NoPictures) }

/** The picture of [url] while it is on screen: leaving the composition stops the request for it. */
@Composable
private fun rememberPicture(
    url: String?,
    widthPx: Int,
): Picture {
    val loader = LocalPictureLoader.current
    // Tied to what it shows: another URL or width never starts with the picture of the one before.
    var picture by
        remember(loader, url, widthPx) {
            val shown = url?.takeUnless(loader::isBroken)
            mutableStateOf(
                when {
                    shown == null -> Picture.Missing
                    else -> loader.cached(shown)?.let(Picture::Shown) ?: Picture.Loading
                },
            )
        }
    LaunchedEffect(loader, url, widthPx) {
        if (url == null || widthPx <= 0 || loader.isBroken(url)) return@LaunchedEffect
        loader.source.observe(url).collect { state ->
            picture =
                when (state) {
                    ImageState.Loading -> {
                        loader.cached(url)?.let(Picture::Shown) ?: Picture.Loading
                    }

                    ImageState.Unavailable -> {
                        Picture.Missing
                    }

                    is ImageState.Ready -> {
                        loader.decode(url, state.file, widthPx)?.let(Picture::Shown) ?: Picture.Missing
                    }
                }
        }
    }
    return picture
}

/** A decorative picture inside its frame, with the placeholder of the design until it is there. */
@Composable
internal fun CatalogPicture(
    url: String?,
    contentScale: ContentScale,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(0.dp),
    placeholderSize: Dp = 32.dp,
) {
    var widthPx by remember { mutableIntStateOf(0) }
    Box(modifier.onSizeChanged { widthPx = it.width }, contentAlignment = Alignment.Center) {
        when (val picture = rememberPicture(url, widthPx)) {
            is Picture.Shown -> {
                Image(
                    bitmap = picture.bitmap,
                    contentDescription = null,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize().padding(padding),
                )
            }

            Picture.Loading -> {
                Placeholder(placeholderSize, pulsing = !rememberReduceMotion())
            }

            Picture.Missing -> {
                Placeholder(placeholderSize, pulsing = false)
            }
        }
    }
}

/** A 20 or 24 dp icon from the backend; an icon that is not there leaves its place empty. */
@Composable
internal fun CatalogIcon(
    url: String,
    size: Dp,
    modifier: Modifier = Modifier,
    colorFilter: ColorFilter? = null,
) {
    var widthPx by remember { mutableIntStateOf(0) }
    Box(modifier.size(size).onSizeChanged { widthPx = it.width }) {
        val picture = rememberPicture(url, widthPx)
        if (picture is Picture.Shown) {
            Image(
                bitmap = picture.bitmap,
                contentDescription = null,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun Placeholder(
    size: Dp,
    pulsing: Boolean,
) {
    Icon(
        painter = painterResource(R.drawable.ic_catalog_image),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(size).then(if (pulsing) Modifier.pulse() else Modifier),
    )
}

/** 1 to 0.5 and back in 1200 ms. Only the layer changes: nothing is recomposed by a frame. */
@Composable
internal fun Modifier.pulse(): Modifier {
    val transition = rememberInfiniteTransition(label = "pulse")
    val alpha =
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.5f,
            animationSpec = infiniteRepeatable(tween(PULSE_MILLIS), RepeatMode.Reverse),
            label = "pulse",
        )
    return graphicsLayer { this.alpha = alpha.value }
}
