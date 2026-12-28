package com.roomplannerar.feature.guide

import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.data.images.ImageState
import com.roomplannerar.core.data.images.PictureStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

private val IconSize = 24.dp
private const val FADE_MILLIS = 150

/** Where the files of the icons come from: [PictureStore] in the app. */
internal interface IconSource {
    fun observe(url: String): Flow<ImageState>

    fun discard(url: String)
}

internal fun PictureStore.asIconSource(): IconSource =
    object : IconSource {
        override fun observe(url: String) = this@asIconSource.observe(url)

        override fun discard(url: String) = this@asIconSource.discard(url)
    }

/** Previews without a source show the empty place. */
private object NoIcons : IconSource {
    override fun observe(url: String): Flow<ImageState> = flowOf(ImageState.Unavailable)

    override fun discard(url: String) = Unit
}

/** Decodes the icon files off the main thread and keeps them, so that a row scrolled back does not blink. */
internal class IconLoader(
    val source: IconSource,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val decoded = ConcurrentHashMap<String, ImageBitmap>()

    fun cached(url: String): ImageBitmap? = decoded[url]

    /** Null when the file is not a picture: it is discarded, to be downloaded again another time. */
    suspend fun decode(
        url: String,
        file: File,
        sizePx: Int,
    ): ImageBitmap? =
        withContext(io) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= sizePx) sample *= 2
            val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            if (bitmap == null) source.discard(url)
            bitmap?.asImageBitmap()?.also { decoded[url] = it }
        }
}

internal val LocalIconLoader = staticCompositionLocalOf { IconLoader(NoIcons) }

/**
 * The place of 24 dp is there also without an icon: no address, not loaded yet or failed leave it empty. The file is
 * monochrome and takes the colour of the text.
 */
@Composable
internal fun TopicIcon(
    url: String?,
    modifier: Modifier = Modifier,
) {
    val loader = LocalIconLoader.current
    val sizePx = with(LocalDensity.current) { IconSize.roundToPx() }
    val icon by
        produceState(url?.let(loader::cached), loader, url) {
            if (url == null) return@produceState
            loader.source.observe(url).collect { state ->
                if (state is ImageState.Ready) value = loader.decode(url, state.file, sizePx)
            }
        }
    val alpha by animateFloatAsState(if (icon == null) 0f else 1f, tween(FADE_MILLIS), label = "icon")
    Box(modifier.size(IconSize)) {
        icon?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
                alpha = alpha,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
