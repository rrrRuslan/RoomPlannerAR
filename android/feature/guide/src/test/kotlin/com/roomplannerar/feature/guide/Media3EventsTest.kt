package com.roomplannerar.feature.guide

import android.app.Application
import android.net.Uri
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.roomplannerar.feature.guide.player.Media3Events
import com.roomplannerar.feature.guide.player.VideoEvent
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** What the screen hears of the events of Media3. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class Media3EventsTest {
    private val sent = mutableListOf<VideoEvent>()
    private var paused = 0
    private val events = Media3Events(send = { sent += it }, pausePlayer = { paused++ })

    private fun at(positionMs: Long) = Player.PositionInfo(null, 0, null, null, 0, positionMs, positionMs, -1, -1)

    private fun discontinuity(
        toMs: Long,
        reason: Int = Player.DISCONTINUITY_REASON_SEEK,
    ) = events.onPositionDiscontinuity(at(0), at(toMs), reason)

    @Test
    fun userGuide_guideVideoPlayback_aLostAudioFocusPauses() {
        events.wanted = true

        events.onPlaybackSuppressionReasonChanged(Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS)
        // The pause of the player itself is reported as a change of its own.
        events.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)

        assertEquals(1, paused)
        assertEquals(listOf<VideoEvent>(VideoEvent.PlayWhenReady(false)), sent)
    }

    @Test
    fun userGuide_guideVideoPlayback_whatTheScreenAskedForIsNotReported() {
        events.wanted = true
        events.onPlayWhenReadyChanged(true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        assertEquals(emptyList<VideoEvent>(), sent)
    }

    @Test
    fun userGuide_guideFullScreenVideo_aSeekIsReportedButNotTheOneForTheLastPicture() {
        events.ownSeekMs = 9_800
        discontinuity(9_800)
        discontinuity(0, Player.DISCONTINUITY_REASON_REMOVE)
        discontinuity(4_000)
        discontinuity(9_800) // the same place, asked by the user later

        assertEquals(listOf<VideoEvent>(VideoEvent.Seeked, VideoEvent.Seeked), sent)
    }

    @Test
    fun userGuide_guideVideoAdvancesToTheNextTopic_theEndOfTheVideo() {
        events.onPlaybackStateChanged(Player.STATE_ENDED)
        assertEquals(listOf(VideoEvent.Buffering(false), VideoEvent.Ended), sent)
    }

    @Test
    fun userGuide_guideVideoLoadFailures_anAnswerOfTheServerIsToldFromABrokenConnection() {
        val spec = DataSpec(Uri.parse("https://api.roomplannerar.invalid/video"))
        val answer = HttpDataSource.InvalidResponseCodeException(404, null, null, emptyMap(), spec, ByteArray(0))
        listOf(answer, IOException("reset")).forEach {
            events.onPlayerError(PlaybackException("failed", it, PlaybackException.ERROR_CODE_IO_UNSPECIFIED))
        }

        assertEquals(listOf(VideoEvent.Failed(refused = true), VideoEvent.Failed()), sent)
    }
}
