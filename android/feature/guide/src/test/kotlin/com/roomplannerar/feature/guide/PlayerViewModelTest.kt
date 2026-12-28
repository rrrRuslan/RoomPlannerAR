package com.roomplannerar.feature.guide

import androidx.lifecycle.SavedStateHandle
import com.roomplannerar.core.data.launch.PartFailure
import com.roomplannerar.core.testing.MainDispatcherRule
import com.roomplannerar.feature.guide.player.VideoEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val Topics =
    listOf(
        topicJson(1, "First"),
        topicJson(2, "Second"),
        topicJson(3, "Third"),
        topicJson(4, "Corners", section = "scans"),
    )

/** The timers and states of the player on virtual time: no video, no network, no sleeping. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var env: GuideTestEnv

    @After
    fun close() = env.close()

    private class Opened(
        val viewModel: PlayerViewModel,
        val player: FakeVideoPlayer,
    ) {
        val state: PlayerUiState get() = viewModel.uiState.value!!
        val video: VideoUiState get() = state.video

        fun act(action: PlayerAction) = viewModel.onAction(action)
    }

    private fun TestScope.open(
        topic: Int = 1,
        online: Boolean = true,
    ): Opened {
        env = GuideTestEnv(folder.root, guideSnapshot(Topics), main.dispatcher)
        env.connectivity.isOnline.value = online
        val viewModel = env.playerViewModel(SavedStateHandle(mapOf(TOPIC_ID_ARG to topicId(topic))), testScheduler)
        runCurrent()
        return Opened(viewModel, env.players.last())
    }

    private fun TestScope.after(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    private fun TestScope.connection(online: Boolean) {
        env.connectivity.isOnline.value = online
        runCurrent()
    }

    /** Loaded, the 2 s passed: the video plays. */
    private fun TestScope.playing(topic: Int = 1): Opened =
        open(topic).also {
            it.player.frame()
            after(2_000)
        }

    private fun url(topic: Int) = "https://api.roomplannerar.invalid/video/$topic"

    @Test
    fun userGuide_guidePlayerNavigation_openATopicOfItsSectionOnly() =
        runTest(main.dispatcher) {
            val opened = open(topic = 2)
            assertEquals(listOf("First", "Second", "Third"), opened.state.topics.map { it.title })
            assertEquals(1, opened.state.current)
            assertFalse(opened.state.isFirst || opened.state.isLast)
            assertEquals(listOf(FakeVideoPlayer.Load(url(2), 0, false)), opened.player.loads)
        }

    @Test
    fun userGuide_guidePlayerNavigation_navigationOffline() =
        runTest(main.dispatcher) {
            val opened = open(online = false)
            assertEquals(VideoFailure.Offline(), opened.video.failure)

            opened.act(PlayerAction.Settled(1))

            assertEquals("Second", opened.state.topic.title)
            assertEquals(VideoFailure.Offline(), opened.video.failure)
            assertTrue(opened.player.loads.isEmpty())
        }

    @Test
    fun userGuide_guidePlayerNavigation_aTopicThatIsNotThereClosesThePlayer() =
        runTest(main.dispatcher) {
            env = GuideTestEnv(folder.root, guideSnapshot(null, PartFailure.Offline), main.dispatcher)
            val viewModel = env.playerViewModel(SavedStateHandle(mapOf(TOPIC_ID_ARG to topicId(1))), testScheduler)
            runCurrent()
            assertTrue(viewModel.gone.value)
            assertNull(viewModel.uiState.value)
        }

    @Test
    fun userGuide_guideVideoPlayback_autoplayOfTheCurrentTopic() =
        runTest(main.dispatcher) {
            val opened = open()
            assertTrue(opened.video.spinner)
            opened.player.frame()
            after(1_999)
            assertFalse(opened.player.playing)
            assertFalse(opened.video.controlsVisible) // the still first frame, no buttons

            after(1)

            assertTrue(opened.player.playing)
            assertTrue(opened.video.controlsVisible)
            after(2_000)
            assertFalse(opened.video.controlsVisible)
        }

    @Test
    fun userGuide_guideVideoPlayback_theFirstFrameAfterTheTwoSeconds() =
        runTest(main.dispatcher) {
            val opened = open()
            after(5_000)
            assertTrue(opened.video.spinner)
            assertTrue(opened.player.playing) // plays as soon as the data is there

            opened.player.frame()
            runCurrent()

            assertFalse(opened.video.spinner)
            assertTrue(opened.video.controlsVisible)
        }

    @Test
    fun userGuide_guideVideoPlayback_touchBeforeTheStartShowsTheControlsAndPlayStartsAtOnce() =
        runTest(main.dispatcher) {
            val opened = open()
            opened.player.frame()
            opened.act(PlayerAction.Tap)
            assertTrue(opened.video.controlsVisible)
            assertFalse(opened.player.playing)

            opened.act(PlayerAction.TogglePlayback)

            assertTrue(opened.player.playing)
        }

    @Test
    fun userGuide_guideVideoPlayback_pauseAndResume() =
        runTest(main.dispatcher) {
            val opened = playing()
            after(3_000)
            opened.act(PlayerAction.Tap)
            opened.player.positionMs = 4_000
            opened.act(PlayerAction.TogglePlayback)
            after(10_000)
            assertFalse(opened.player.playing)
            assertTrue(opened.video.controlsVisible) // on pause they stay

            opened.act(PlayerAction.TogglePlayback)

            assertTrue(opened.player.playing)
            assertEquals(4_000, opened.player.positionMs)
            assertEquals(1, opened.player.loads.size)
            after(2_000)
            assertFalse(opened.video.controlsVisible)
        }

    @Test
    fun userGuide_guideVideoPlayback_aSecondTouchHidesTheControls() =
        runTest(main.dispatcher) {
            val opened = playing()
            after(3_000)
            opened.act(PlayerAction.Tap)
            assertTrue(opened.video.controlsVisible)
            opened.act(PlayerAction.Tap)
            assertFalse(opened.video.controlsVisible)
        }

    @Test
    fun userGuide_guideScreensAreAccessible_controlsNeverHideForAScreenReader() =
        runTest(main.dispatcher) {
            val opened = open()
            opened.viewModel.onKeepControls(true)
            opened.player.frame()
            assertTrue(opened.video.controlsVisible) // also before the start
            after(60_000)
            assertTrue(opened.video.controlsVisible)
        }

    @Test
    fun userGuide_guideVideoPlayback_switchingTopicsResetsThePreviousVideo() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.player.positionMs = 7_000

            opened.act(PlayerAction.Settled(1))

            assertEquals(FakeVideoPlayer.Load(url(2), 0, false), opened.player.loads.last())
            assertFalse(opened.player.playing)
            assertFalse(opened.video.hasFrame)
            opened.player.frame()
            after(2_000)
            assertTrue(opened.player.playing)
            opened.act(PlayerAction.Settled(0))
            assertEquals(
                0,
                opened.player.loads
                    .last()
                    .positionMs,
            ) // from the beginning again
        }

    @Test
    fun userGuide_guideVideoPlayback_appGoesToBackground() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.player.positionMs = 5_000

            opened.viewModel.onForeground(false)
            after(60_000)
            opened.viewModel.onForeground(true)
            after(10_000)

            assertFalse(opened.player.playing)
            assertTrue(opened.video.controlsVisible)
            assertEquals(5_000, opened.player.positionMs)
        }

    @Test
    fun userGuide_guideVideoPlayback_backgroundBeforeTheStartCancelsIt() =
        runTest(main.dispatcher) {
            val opened = open()
            opened.player.frame()
            opened.viewModel.onForeground(false)
            after(5_000)
            opened.viewModel.onForeground(true)
            after(5_000)
            assertFalse(opened.player.playing)
            assertTrue(opened.video.controlsVisible)
        }

    @Test
    fun userGuide_guideVideoPlayback_slowNetwork() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.player.buffering(true)
            after(14_000)
            assertTrue(opened.video.spinner)

            opened.player.buffering(false)
            after(14_000)

            assertFalse(opened.video.spinner)
            assertNull(opened.video.failure)
            assertTrue(opened.player.playing)
        }

    @Test
    fun userGuide_guideVideoPlayback_aCallOrAnotherSoundPauses() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.player.send(VideoEvent.PlayWhenReady(false))
            after(10_000)
            assertFalse(opened.video.playing)
            assertTrue(opened.video.controlsVisible)
        }

    @Test
    fun userGuide_guideVideoAdvancesToTheNextTopic_autoAdvance() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.player.send(VideoEvent.Ended)
            after(1_999)
            assertEquals(0, opened.state.target)

            after(1)
            assertEquals(1, opened.state.target) // the pages turn
            opened.act(PlayerAction.Settled(1))
            opened.player.frame()
            after(2_000)

            assertEquals("Second", opened.state.topic.title)
            assertTrue(opened.player.playing)
        }

    @Test
    fun userGuide_guideVideoAdvancesToTheNextTopic_lastTopicEnds() =
        runTest(main.dispatcher) {
            val opened = playing(topic = 3)
            opened.player.positionMs = 9_000
            opened.player.send(VideoEvent.Ended)
            after(10_000)
            assertEquals(2, opened.state.target)
            assertTrue(opened.video.ended)
            assertTrue(opened.video.controlsVisible) // "Play again"

            opened.act(PlayerAction.TogglePlayback)

            assertTrue(opened.player.playing)
            assertEquals(0, opened.player.positionMs)
            assertFalse(opened.video.ended)
        }

    @Test
    fun userGuide_guideVideoAdvancesToTheNextTopic_userSwitchesDuringTheDelay() =
        runTest(main.dispatcher) {
            val opened = playing(topic = 2)
            opened.player.send(VideoEvent.Ended)
            after(1_000)

            opened.act(PlayerAction.Settled(0))
            after(5_000)

            assertEquals(0, opened.state.current)
            assertEquals(0, opened.state.target)
        }

    @Test
    fun userGuide_guideVideoAdvancesToTheNextTopic_aTouchDuringTheDelayStartsAgain() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.player.positionMs = 9_000
            opened.player.send(VideoEvent.Ended)
            after(1_000)

            opened.act(PlayerAction.Tap)
            after(5_000)

            assertEquals(0, opened.state.target)
            assertTrue(opened.player.playing)
            assertEquals(0, opened.player.positionMs)
        }

    @Test
    fun userGuide_guideVideoAdvancesToTheNextTopic_noAdvanceAfterTheAppWasInTheBackground() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.player.send(VideoEvent.Ended)
            opened.viewModel.onForeground(false)
            after(5_000)
            opened.viewModel.onForeground(true)
            after(5_000)
            assertEquals(0, opened.state.target)
            assertTrue(opened.video.controlsVisible)
        }

    @Test
    fun userGuide_guideFullScreenVideo_enterAndExit() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.act(PlayerAction.FullScreen)
            assertTrue(opened.state.fullScreen)
            opened.player.positionMs = 20_000 // sought with the controls of the system

            opened.act(PlayerAction.ExitFullScreen)

            assertFalse(opened.state.fullScreen)
            assertTrue(opened.player.playing)
            assertEquals(20_000, opened.player.positionMs)
            assertEquals(1, opened.player.loads.size)
        }

    @Test
    fun userGuide_guideFullScreenVideo_pausedThereStaysPausedWithTheControls() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.act(PlayerAction.FullScreen)
            opened.player.send(VideoEvent.PlayWhenReady(false))

            opened.act(PlayerAction.ExitFullScreen)
            after(10_000)

            assertFalse(opened.video.playing)
            assertTrue(opened.video.controlsVisible)
        }

    @Test
    fun userGuide_guideFullScreenVideo_onlyAfterTheFirstFrame() =
        runTest(main.dispatcher) {
            val opened = open()
            opened.act(PlayerAction.FullScreen)
            assertFalse(opened.state.fullScreen)
        }

    @Test
    fun userGuide_guideFullScreenVideo_videoEndsInFullScreen() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.act(PlayerAction.FullScreen)

            opened.player.send(VideoEvent.Ended)

            assertFalse(opened.state.fullScreen)
            after(2_000)
            assertEquals(1, opened.state.target)
        }

    @Test
    fun userGuide_guideFullScreenVideo_connectionLost() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.act(PlayerAction.FullScreen)
            connection(false)
            assertTrue(opened.state.fullScreen) // the buffer plays on

            opened.player.buffering(true)

            assertFalse(opened.state.fullScreen)
            assertEquals(VideoFailure.Offline(), opened.video.failure)
        }

    @Test
    fun userGuide_guideVideoLoadFailures_openAVideoOffline() =
        runTest(main.dispatcher) {
            val opened = open(online = false)
            assertEquals(VideoFailure.Offline(), opened.video.failure)
            assertFalse(opened.video.spinner)
        }

    @Test
    fun userGuide_guideVideoLoadFailures_serverErrorOrMissingVideoAffectsItsTopicOnly() =
        runTest(main.dispatcher) {
            val opened = open()
            opened.player.send(VideoEvent.Failed())
            assertEquals(VideoFailure.Error, opened.video.failure)
            assertFalse(opened.player.loaded)

            opened.act(PlayerAction.Settled(1))

            assertNull(opened.video.failure)
            assertTrue(opened.player.loaded)
        }

    @Test
    fun userGuide_guideVideoLoadFailures_startTimeout() =
        runTest(main.dispatcher) {
            val opened = open()
            after(14_999)
            assertNull(opened.video.failure)
            after(1)
            assertEquals(VideoFailure.Error, opened.video.failure)
            assertFalse(opened.player.loaded)
        }

    @Test
    fun userGuide_guideVideoLoadFailures_theServerStopsInTheMiddle() =
        runTest(main.dispatcher) {
            val opened = playing()
            after(60_000)
            opened.player.buffering(true)
            after(15_000)
            assertEquals(VideoFailure.Error, opened.video.failure)
        }

    @Test
    fun userGuide_guideVideoLoadFailures_theTimeoutCountsInTheForegroundOnly() =
        runTest(main.dispatcher) {
            val opened = open()
            after(10_000)
            opened.viewModel.onForeground(false)
            after(60_000)
            opened.viewModel.onForeground(true)
            after(4_999)
            assertNull(opened.video.failure)
            after(1)
            assertEquals(VideoFailure.Error, opened.video.failure)
        }

    @Test
    fun userGuide_guideVideoLoadFailures_connectionLostDuringPlaybackAndRestored() =
        runTest(main.dispatcher) {
            val opened = playing()
            connection(false)
            assertNull(opened.video.failure)
            assertTrue(opened.player.playing) // what is loaded plays out
            opened.player.positionMs = 12_000
            opened.player.buffering(true)
            assertEquals(VideoFailure.Offline(), opened.video.failure)

            connection(true)

            assertEquals(FakeVideoPlayer.Load(url(1), 12_000, true), opened.player.loads.last())
            assertNull(opened.video.failure)
        }

    @Test
    fun userGuide_guideVideoLoadFailures_connectionRestoredAndTheAttemptFails() =
        runTest(main.dispatcher) {
            val opened = open(online = false)
            connection(true)
            assertEquals(listOf(FakeVideoPlayer.Load(url(1), 0, true)), opened.player.loads)
            assertTrue(opened.video.spinner)

            opened.player.send(VideoEvent.Failed())
            after(10_000)

            assertEquals(VideoFailure.Error, opened.video.failure)
            assertEquals(1, opened.player.loads.size)
        }

    @Test
    fun userGuide_guideVideoLoadFailures_connectionRestoredInTheBackground() =
        runTest(main.dispatcher) {
            val opened = open(online = false)
            opened.viewModel.onForeground(false)
            connection(true)
            assertTrue(opened.player.loads.isEmpty())

            opened.viewModel.onForeground(true)

            assertEquals(listOf(FakeVideoPlayer.Load(url(1), 0, false)), opened.player.loads)
            opened.player.frame()
            after(10_000)
            assertFalse(opened.player.playing)
            assertTrue(opened.video.controlsVisible)
        }

    @Test
    fun userGuide_guideVideoLoadFailures_retrySucceeds() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.player.positionMs = 3_000
            opened.player.send(VideoEvent.Failed())

            opened.act(PlayerAction.Retry)

            assertEquals(FakeVideoPlayer.Load(url(1), 3_000, true), opened.player.loads.last())
            assertTrue(opened.video.spinner)
            opened.player.frame()
            assertTrue(opened.video.playing)
            after(20_000)
            assertNull(opened.video.failure)
        }

    @Test
    fun userGuide_guideVideoLoadFailures_retryWithoutAConnection() =
        runTest(main.dispatcher) {
            val opened = open(online = false)
            opened.act(PlayerAction.Retry)
            assertEquals(VideoFailure.Offline(stillOffline = true), opened.video.failure)
            assertTrue(opened.player.loads.isEmpty())
        }

    @Test
    fun userGuide_guideFullScreenVideo_playOfTheSystemControlsAfterTheEndStartsOver() =
        runTest(main.dispatcher) {
            val opened = playing(topic = 3)
            opened.player.send(VideoEvent.Ended)
            opened.act(PlayerAction.FullScreen)

            opened.player.send(VideoEvent.PlayWhenReady(true))

            assertFalse(opened.video.ended)
            assertTrue(opened.video.playing)
            assertEquals(0, opened.player.positionMs)
            // The next end is an end again: full screen closes.
            opened.player.send(VideoEvent.Ended)
            assertTrue(opened.video.ended)
            assertFalse(opened.state.fullScreen)
        }

    @Test
    fun userGuide_guideFullScreenVideo_aSeekAfterTheEndLeavesTheEnd() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.player.send(VideoEvent.Ended)

            opened.player.send(VideoEvent.Seeked)
            after(5_000)

            assertFalse(opened.video.ended)
            assertFalse(opened.video.advancing)
            assertEquals(0, opened.state.target)
            assertTrue(opened.video.controlsVisible)
        }

    @Test
    fun userGuide_guideFullScreenVideo_theLastPictureIsPutBackAfterFullScreen() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.act(PlayerAction.FullScreen)

            opened.player.send(VideoEvent.Ended)
            opened.player.buffering(true)

            assertEquals(1, opened.player.lastFrames)
            assertFalse(opened.video.spinner)
        }

    @Test
    fun userGuide_guideVideoAdvancesToTheNextTopic_noExtraSeekAtTheEndInTheWindow() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.player.send(VideoEvent.Ended)
            assertEquals(0, opened.player.lastFrames)
        }

    @Test
    fun userGuide_guideVideoAdvancesToTheNextTopic_aTurnStoppedByAFingerStartsAgain() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.player.send(VideoEvent.Ended)
            after(2_000)
            assertEquals(1, opened.state.target)

            opened.act(PlayerAction.Settled(0)) // the pages came back

            assertEquals(0, opened.state.target)
            assertFalse(opened.video.ended || opened.video.advancing)
            assertTrue(opened.player.playing)
        }

    @Test
    fun userGuide_guideVideoLoadFailures_aSeekInTheBufferWithoutAConnectionPlaysOn() =
        runTest(main.dispatcher) {
            val opened = playing()
            connection(false)

            opened.player.send(VideoEvent.Seeked)
            opened.player.buffering(true)
            after(100)
            opened.player.buffering(false)
            after(20_000)

            assertNull(opened.video.failure)
            assertTrue(opened.player.loaded)
            // The next wait without a seek is the end of the buffer.
            opened.player.buffering(true)
            assertEquals(VideoFailure.Offline(), opened.video.failure)
        }

    @Test
    fun userGuide_guideVideoLoadFailures_aSeekBeyondTheBufferWithoutAConnection() =
        runTest(main.dispatcher) {
            val opened = playing()
            connection(false)
            opened.player.positionMs = 40_000

            opened.player.send(VideoEvent.Seeked)
            opened.player.buffering(true)
            after(999)
            assertNull(opened.video.failure)
            after(1)

            assertEquals(VideoFailure.Offline(), opened.video.failure)
            connection(true)
            assertEquals(FakeVideoPlayer.Load(url(1), 40_000, true), opened.player.loads.last())
        }

    @Test
    fun userGuide_guideVideoLoadFailures_aConnectionBrokenInTheBackgroundIsTakenUpPaused() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.player.positionMs = 7_000
            opened.viewModel.onForeground(false)
            opened.player.send(VideoEvent.Failed())

            opened.viewModel.onForeground(true)

            assertNull(opened.video.failure)
            assertEquals(FakeVideoPlayer.Load(url(1), 7_000, false), opened.player.loads.last())
            opened.player.frame()
            after(10_000)
            assertFalse(opened.player.playing)
            assertTrue(opened.video.controlsVisible)
        }

    @Test
    fun userGuide_guideVideoLoadFailures_aRefusalInTheBackgroundIsNotRepeated() =
        runTest(main.dispatcher) {
            val opened = playing()
            opened.viewModel.onForeground(false)
            opened.player.send(VideoEvent.Failed(refused = true))

            opened.viewModel.onForeground(true)

            assertEquals(VideoFailure.Error, opened.video.failure)
            assertEquals(1, opened.player.loads.size)
        }

    @Test
    fun userGuide_guidePlayerNavigation_theCurrentTopicComesBackAfterTheProcessDies() =
        runTest(main.dispatcher) {
            env = GuideTestEnv(folder.root, guideSnapshot(Topics), main.dispatcher)
            val saved = SavedStateHandle(mapOf(TOPIC_ID_ARG to topicId(1)))
            val first = env.playerViewModel(saved, testScheduler)
            runCurrent()
            first.onAction(PlayerAction.Settled(2))

            val restored = env.playerViewModel(saved, testScheduler)
            runCurrent()

            assertEquals(
                "Third",
                restored.uiState.value!!
                    .topic.title,
            )
        }
}
