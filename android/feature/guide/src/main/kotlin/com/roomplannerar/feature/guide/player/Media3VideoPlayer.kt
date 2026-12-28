@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.roomplannerar.feature.guide.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.extractor.text.SubtitleParser
import com.roomplannerar.core.network.asset.assetClient
import okhttp3.OkHttpClient

/** The bytes of a video: streamed by the URL of the guide, one `Range`, no redirects, nothing kept on disk. */
internal fun guideDataSource(client: OkHttpClient): DataSource.Factory = OkHttpDataSource.Factory(assetClient(client))

/**
 * An error the server answered with (404, 429, 503, a redirect) is not asked again: a video is not repeated by
 * itself (`getAsset`). A broken connection is retried, as the library does.
 */
private class NoRetryOfAnswers : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
        if (loadErrorInfo.exception.isRefusal()) C.TIME_UNSET else super.getRetryDelayMsFor(loadErrorInfo)
}

/** How far from the end the last picture is taken: a few frames, so that one reaches the new surface. */
private const val LAST_FRAME_BACK_MS = 200L

/** ExoPlayer for the MP4 files of the guide. Sound follows the media volume and gives way to other sound. */
internal class Media3VideoPlayer(
    context: Context,
    dataSource: DataSource.Factory,
) : VideoPlayer {
    override var listener: ((VideoEvent) -> Unit)? = null

    private val events = Media3Events(send = { listener?.invoke(it) }, pausePlayer = { exo.pause() })

    /** For the views that show the picture. */
    val exo: ExoPlayer =
        ExoPlayer
            .Builder(
                context,
                // Only MP4: the other formats are left out of the release build.
                ProgressiveMediaSource
                    .Factory(
                        dataSource,
                        ExtractorsFactory { arrayOf(Mp4Extractor(SubtitleParser.Factory.UNSUPPORTED)) },
                    ).setLoadErrorHandlingPolicy(NoRetryOfAnswers()),
            ).build()
            .apply {
                val sound =
                    AudioAttributes
                        .Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build()
                setAudioAttributes(sound, true)
                setHandleAudioBecomingNoisy(true)
                addListener(events)
            }

    override val positionMs: Long get() = exo.currentPosition

    override fun load(
        url: String,
        positionMs: Long,
        play: Boolean,
    ) {
        events.wanted = play
        events.ownSeekMs = null
        exo.setMediaItem(MediaItem.fromUri(url), positionMs)
        exo.playWhenReady = play
        exo.prepare()
    }

    override fun play() {
        events.wanted = true
        exo.play()
    }

    override fun pause() {
        events.wanted = false
        exo.pause()
    }

    override fun seekTo(positionMs: Long) = exo.seekTo(positionMs)

    override fun showLastFrame() {
        val duration = exo.duration
        if (duration == C.TIME_UNSET) return
        val at = (duration - LAST_FRAME_BACK_MS).coerceAtLeast(0)
        events.ownSeekMs = at
        exo.seekTo(at)
    }

    override fun unload() {
        pause()
        exo.stop()
        exo.clearMediaItems()
    }

    override fun release() {
        listener = null
        exo.release()
    }
}
