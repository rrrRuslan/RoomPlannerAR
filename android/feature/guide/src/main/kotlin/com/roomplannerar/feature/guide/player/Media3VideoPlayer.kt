@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.roomplannerar.feature.guide.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.extractor.text.SubtitleParser
import com.roomplannerar.core.network.asset.assetClient
import okhttp3.OkHttpClient

/** The bytes of a video: streamed by the URL of the guide, one `Range`, no redirects, nothing kept on disk. */
internal fun guideDataSource(client: OkHttpClient): DataSource.Factory = OkHttpDataSource.Factory(assetClient(client))

/** ExoPlayer for the MP4 files of the guide. Sound follows the media volume and gives way to other sound. */
internal class Media3VideoPlayer(
    context: Context,
    dataSource: DataSource.Factory,
) : VideoPlayer {
    override var listener: ((VideoEvent) -> Unit)? = null

    /** What the screen asked for last: a different value of the player is a change of its own. */
    private var wanted = false

    /** For the views that show the picture. */
    val exo: ExoPlayer =
        ExoPlayer
            .Builder(
                context,
                // Only MP4: the other formats are left out of the release build.
                ProgressiveMediaSource.Factory(
                    dataSource,
                    ExtractorsFactory { arrayOf(Mp4Extractor(SubtitleParser.Factory.UNSUPPORTED)) },
                ),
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
                addListener(Events())
            }

    override val positionMs: Long get() = exo.currentPosition

    override fun load(
        url: String,
        positionMs: Long,
        play: Boolean,
    ) {
        wanted = play
        exo.setMediaItem(MediaItem.fromUri(url), positionMs)
        exo.playWhenReady = play
        exo.prepare()
    }

    override fun play() {
        wanted = true
        exo.play()
    }

    override fun pause() {
        wanted = false
        exo.pause()
    }

    override fun seekTo(positionMs: Long) = exo.seekTo(positionMs)

    override fun unload() {
        pause()
        exo.stop()
        exo.clearMediaItems()
    }

    override fun release() {
        listener = null
        exo.release()
    }

    private inner class Events : Player.Listener {
        override fun onRenderedFirstFrame() = emit(VideoEvent.FirstFrame)

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    emit(VideoEvent.Buffering(true))
                }

                Player.STATE_READY -> {
                    emit(VideoEvent.Buffering(false))
                }

                Player.STATE_ENDED -> {
                    emit(VideoEvent.Buffering(false))
                    emit(VideoEvent.Ended)
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) = emit(VideoEvent.Failed)

        override fun onPlayWhenReadyChanged(
            playWhenReady: Boolean,
            reason: Int,
        ) {
            if (playWhenReady == wanted) return
            wanted = playWhenReady
            emit(VideoEvent.PlayWhenReady(playWhenReady))
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            // Without this the player would go on by itself when the call or the other sound ends.
            if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) {
                exo.pause()
            }
        }

        private fun emit(event: VideoEvent) {
            listener?.invoke(event)
        }
    }
}
