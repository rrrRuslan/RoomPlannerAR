@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.roomplannerar.feature.guide.player

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource

/** True when the server answered with an error. */
internal fun Throwable.isRefusal(): Boolean =
    generateSequence(this) { it.cause }.any { it is HttpDataSource.InvalidResponseCodeException }

/** What the events of the library mean for the screen. */
internal class Media3Events(
    private val send: (VideoEvent) -> Unit,
    private val pausePlayer: () -> Unit,
) : Player.Listener {
    /** What the screen asked for last: a different value of the player is a change of its own. */
    var wanted = false

    /** A seek of the player itself, not reported. */
    var ownSeekMs: Long? = null

    override fun onRenderedFirstFrame() = send(VideoEvent.FirstFrame)

    override fun onPlaybackStateChanged(playbackState: Int) {
        when (playbackState) {
            Player.STATE_BUFFERING -> {
                send(VideoEvent.Buffering(true))
            }

            Player.STATE_READY -> {
                send(VideoEvent.Buffering(false))
            }

            Player.STATE_ENDED -> {
                send(VideoEvent.Buffering(false))
                send(VideoEvent.Ended)
            }
        }
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        if (reason != Player.DISCONTINUITY_REASON_SEEK) return
        val own = newPosition.positionMs == ownSeekMs
        ownSeekMs = null
        if (!own) send(VideoEvent.Seeked)
    }

    override fun onPlayerError(error: PlaybackException) = send(VideoEvent.Failed(refused = error.isRefusal()))

    override fun onPlayWhenReadyChanged(
        playWhenReady: Boolean,
        reason: Int,
    ) {
        if (playWhenReady == wanted) return
        wanted = playWhenReady
        send(VideoEvent.PlayWhenReady(playWhenReady))
    }

    override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
        // Without this the player would go on by itself when the call or the other sound ends.
        if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) {
            pausePlayer()
        }
    }
}
