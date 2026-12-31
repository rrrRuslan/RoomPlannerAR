package com.roomplannerar.feature.guide

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.data.connectivity.ConnectivityMonitor
import com.roomplannerar.core.data.guide.GuideRepository
import com.roomplannerar.core.data.guide.GuideState
import com.roomplannerar.core.data.guide.GuideTopic
import com.roomplannerar.feature.guide.player.VideoEvent
import com.roomplannerar.feature.guide.player.VideoPlayer
import com.roomplannerar.feature.guide.player.VideoPlayerFactory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** The argument of the player destination. */
internal const val TOPIC_ID_ARG = "topicId"

/** Set for the intro video of onboarding: the player then holds its topic alone, with nothing to go on to. */
internal const val SINGLE_TOPIC_ARG = "singleTopic"

private val StartDelay = 2.seconds
private val ControlsTime = 2.seconds
private val AdvanceDelay = 2.seconds
private val LoadTimeout = 15.seconds

/** How long a seek may wait for data without a connection: what is in the buffer comes at once. */
private val SeekGrace = 1.seconds

private enum class Start { Delayed, Playing, Paused }

/**
 * The timers and states of the player: the start after 2 s, the time-out of 15 s (counted in the foreground only), the
 * next topic after the end, the failures and the return of the connection. The video itself is behind [VideoPlayer].
 * The topics are those of the moment the player opened.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // one state machine: each event and action is a small step of it
class PlayerViewModel
    @Inject
    constructor(
        private val savedState: SavedStateHandle,
        repository: GuideRepository,
        private val connectivity: ConnectivityMonitor,
        factory: VideoPlayerFactory,
        private val time: TimeSource,
    ) : ViewModel() {
        val player: VideoPlayer = factory.create()

        private val state = MutableStateFlow<PlayerUiState?>(null)

        /** Null until the topics are read. */
        val uiState: StateFlow<PlayerUiState?> = state.asStateFlow()

        private val goneState = MutableStateFlow(false)

        /** The topic is not there (restored after the process died): back to the menu. */
        val gone: StateFlow<Boolean> = goneState.asStateFlow()

        private var videos = emptyList<GuideTopic>()
        private var foreground = true
        private var keepControls = false
        private var restorePending = false
        private var resumeAt = 0L

        /** The wait for data comes from a seek: it may be in the buffer, or not. */
        private var seeking = false

        private var startJob: Job? = null
        private var hideJob: Job? = null
        private var advanceJob: Job? = null
        private var starveJob: Job? = null
        private var timeoutJob: Job? = null
        private var timeoutLeft = LoadTimeout
        private var timeoutMark: TimeMark? = null

        init {
            player.listener = ::onEvent
            viewModelScope.launch {
                val content = repository.state.first { it != GuideState.Loading } as? GuideState.Content
                val id = savedState.get<String>(TOPIC_ID_ARG)
                val section = content?.topics?.firstOrNull { it.id == id }?.section
                if (content == null || section == null) {
                    goneState.value = true
                    return@launch
                }
                val single = savedState.get<Boolean>(SINGLE_TOPIC_ARG) == true
                videos = content.topics.filter { if (single) it.id == id else it.section == section }
                val index = videos.indexOfFirst { it.id == id }
                val topics = videos.map { TopicUi(it.id, it.title, it.iconUrl) }.toImmutableList()
                state.value = PlayerUiState(section, topics, index)
                open(index)
                connectivity.isOnline.drop(1).collect(::onConnection)
            }
        }

        fun onAction(action: PlayerAction) {
            val now = state.value ?: return
            when (action) {
                // Navigation: the route handles it.
                PlayerAction.Back -> Unit

                is PlayerAction.Settled -> settled(now, action.page)

                PlayerAction.Tap -> tap(now.video)

                PlayerAction.TogglePlayback -> toggle(now.video)

                PlayerAction.FullScreen -> if (now.video.hasFrame) state.value = now.copy(fullScreen = true)

                PlayerAction.ExitFullScreen -> state.value = now.copy(fullScreen = false)

                PlayerAction.Retry -> retry(now.video)
            }
        }

        /** The screen is being left: nothing starts or goes on playing while it fades away. */
        fun stop() {
            cancelTimers()
            player.pause()
        }

        fun onForeground(visible: Boolean) {
            if (foreground == visible) return
            foreground = visible
            val now = state.value ?: return
            if (!visible) {
                startJob?.cancel()
                advanceJob?.cancel()
                starveJob?.cancel()
                state.value = now.copy(target = now.current)
                if (now.video.failure == null) {
                    player.pause()
                    video { it.copy(started = true, playing = false, advancing = false) }
                }
            } else if (restorePending && now.video.failure != null && connectivity.isOnline.value) {
                load(Start.Paused, resumeAt)
            }
            watch()
        }

        fun onKeepControls(keep: Boolean) {
            keepControls = keep
            video { it.copy(keepControls = keep) }
        }

        private fun video(change: (VideoUiState) -> VideoUiState) {
            val now = state.value ?: return
            state.value = now.copy(video = change(now.video))
        }

        private fun settled(
            now: PlayerUiState,
            page: Int,
        ) {
            if (page != now.current && page in videos.indices) {
                open(page)
            } else if (now.target != now.current) {
                // The turn to the next topic was stopped by a finger and came back: as a touch in the pause.
                if (now.video.advancing) replay() else state.value = now.copy(target = now.current)
            }
        }

        private fun open(index: Int) {
            val now = state.value ?: return
            cancelTimers()
            player.unload()
            // After the process dies the player comes back to this topic, not to the one it was opened with.
            savedState[TOPIC_ID_ARG] = videos[index].id
            resumeAt = 0
            restorePending = false
            state.value =
                now.copy(
                    current = index,
                    target = index,
                    fullScreen = false,
                    video = VideoUiState(keepControls = keepControls),
                )
            if (connectivity.isOnline.value) {
                load(Start.Delayed, 0)
            } else {
                video { it.copy(failure = VideoFailure.Offline()) }
            }
        }

        private fun load(
            start: Start,
            positionMs: Long,
        ) {
            val now = state.value ?: return
            cancelTimers()
            restorePending = false
            val playing = start == Start.Playing && foreground
            val started = start != Start.Delayed || !foreground
            state.value =
                now.copy(video = VideoUiState(playing = playing, started = started, keepControls = keepControls))
            player.load(videos[now.current].videoUrl, positionMs, playing)
            if (!started) {
                startJob =
                    viewModelScope.launch {
                        delay(StartDelay)
                        play()
                    }
            }
            watch()
        }

        private fun play() {
            startJob?.cancel()
            video { it.copy(started = true, playing = true) }
            player.play()
            showControls()
        }

        private fun pause() {
            startJob?.cancel()
            hideJob?.cancel()
            video { it.copy(started = true, playing = false) }
            player.pause()
        }

        private fun toggle(video: VideoUiState) {
            if (video.failure != null) return
            when {
                video.ended -> replay()
                video.playing -> pause()
                else -> play()
            }
        }

        private fun replay() {
            val now = state.value ?: return
            advanceJob?.cancel()
            state.value =
                now.copy(
                    target = now.current,
                    video = now.video.copy(ended = false, advancing = false, started = true, playing = true),
                )
            player.seekTo(0)
            player.play()
            showControls()
            watch()
        }

        private fun tap(video: VideoUiState) {
            if (video.failure != null) return
            if (video.advancing) {
                // A touch in the pause before the next topic cancels it and starts the video again.
                replay()
            } else if (video.controlsShown) {
                hideJob?.cancel()
                video { it.copy(controlsShown = false) }
            } else {
                showControls()
            }
        }

        /** Shows the controls; while the video plays they hide again after 2 s. */
        private fun showControls() {
            hideJob?.cancel()
            video { it.copy(controlsShown = true) }
            if (state.value?.video?.playing != true) return
            hideJob =
                viewModelScope.launch {
                    delay(ControlsTime)
                    video { it.copy(controlsShown = false) }
                }
        }

        private fun onEvent(event: VideoEvent) {
            val video = state.value?.video?.takeIf { it.failure == null } ?: return
            when (event) {
                VideoEvent.FirstFrame -> onFirstFrame(video)
                is VideoEvent.Buffering -> onBuffering(video, event.buffering)
                VideoEvent.Seeked -> onSeeked(video)
                VideoEvent.Ended -> onEnded(video)
                is VideoEvent.Failed -> onFailed(event.refused)
                is VideoEvent.PlayWhenReady -> onPlayWhenReady(video, event.play)
            }
        }

        private fun onEnded(video: VideoUiState) {
            if (!video.ended) ended()
        }

        private fun onFailed(refused: Boolean) {
            val away = !foreground
            fail(lostOr(VideoFailure.Error))
            // A connection broken in the background is taken up again on the return, paused at the same place.
            // What the server refused is not asked again by itself (`getAsset`).
            if (away && !refused) restorePending = true
        }

        private fun onPlayWhenReady(
            video: VideoUiState,
            playing: Boolean,
        ) {
            if (video.playing == playing) return
            // "Play" of the system controls after the end starts over.
            if (video.ended) replay() else changedByPlayer(playing)
        }

        /** A seek after the end, by the system controls, takes the video out of the end. */
        private fun onSeeked(video: VideoUiState) {
            seeking = true
            if (!video.ended) return
            val now = state.value ?: return
            advanceJob?.cancel()
            state.value = now.copy(target = now.current, video = video.copy(ended = false, advancing = false))
            watch()
        }

        /** Without a connection a video does not fail because of the server. */
        private fun lostOr(failure: VideoFailure) = if (connectivity.isOnline.value) failure else VideoFailure.Offline()

        private fun onFirstFrame(video: VideoUiState) {
            // Reported again for a new surface, as in full screen.
            if (video.hasFrame) return
            video { it.copy(hasFrame = true) }
            if (video.playing) showControls()
            watch()
        }

        private fun onBuffering(
            video: VideoUiState,
            buffering: Boolean,
        ) {
            video { it.copy(buffering = buffering) }
            if (!buffering) {
                seeking = false
                starveJob?.cancel()
            }
            watch()
            val waitsInPlayback = buffering && video.hasFrame && !video.ended
            if (waitsInPlayback && !connectivity.isOnline.value) starve()
        }

        /**
         * A wait for data without a connection. In playback it means that what was loaded has played out; after a
         * seek the data may well be in the buffer, so it has a moment to come.
         */
        private fun starve() {
            if (!seeking) {
                fail(VideoFailure.Offline())
                return
            }
            starveJob?.cancel()
            starveJob =
                viewModelScope.launch {
                    delay(SeekGrace)
                    fail(VideoFailure.Offline())
                }
        }

        private fun changedByPlayer(playing: Boolean) {
            startJob?.cancel()
            hideJob?.cancel()
            video { it.copy(started = true, playing = playing) }
            if (playing) showControls()
        }

        private fun ended() {
            val now = state.value ?: return
            startJob?.cancel()
            hideJob?.cancel()
            val advancing = !now.isLast && foreground
            state.value =
                now.copy(
                    fullScreen = false,
                    video =
                        now.video.copy(
                            ended = true,
                            advancing = advancing,
                            started = true,
                            playing = false,
                            buffering = false,
                            controlsShown = false,
                        ),
                )
            player.pause()
            // The window gets a new surface on the way out of full screen: without this it stays empty.
            if (now.fullScreen && connectivity.isOnline.value) player.showLastFrame()
            watch()
            if (advancing) {
                advanceJob =
                    viewModelScope.launch {
                        delay(AdvanceDelay)
                        state.value = state.value?.let { it.copy(target = it.current + 1) }
                    }
            }
        }

        /** The other topics are not touched: each is loaded anew when it becomes current. */
        private fun fail(failure: VideoFailure) {
            val now = state.value ?: return
            if (now.video.hasFrame) resumeAt = player.positionMs
            cancelTimers()
            state.value =
                now.copy(
                    target = now.current,
                    fullScreen = false,
                    video = VideoUiState(failure = failure, keepControls = keepControls),
                )
            player.unload()
        }

        private fun onConnection(online: Boolean) {
            val video = state.value?.video ?: return
            if (!online) {
                // With data in the buffer the video plays on; [VideoEvent.Buffering] ends it.
                if (video.spinner) {
                    if (video.hasFrame) starve() else fail(VideoFailure.Offline())
                }
            } else {
                starveJob?.cancel()
                if (video.failure is VideoFailure.Offline) {
                    if (foreground) load(Start.Playing, resumeAt) else restorePending = true
                }
            }
        }

        private fun retry(video: VideoUiState) {
            if (video.failure == null) return
            if (connectivity.isOnline.value) {
                load(Start.Playing, resumeAt)
            } else {
                video { it.copy(failure = VideoFailure.Offline(stillOffline = true)) }
            }
        }

        /** The 15 s until the first frame, and of each wait for data later; they stand still in the background. */
        private fun watch() {
            val waiting = state.value?.video?.spinner == true
            val job = timeoutJob
            if (!waiting) {
                job?.cancel()
                timeoutJob = null
                timeoutLeft = LoadTimeout
            } else if (!foreground) {
                if (job != null) {
                    job.cancel()
                    timeoutJob = null
                    timeoutMark?.let { timeoutLeft -= it.elapsedNow() }
                }
            } else if (job == null) {
                timeoutMark = time.markNow()
                timeoutJob =
                    viewModelScope.launch {
                        delay(timeoutLeft)
                        fail(lostOr(VideoFailure.Error))
                    }
            }
        }

        private fun cancelTimers() {
            startJob?.cancel()
            hideJob?.cancel()
            advanceJob?.cancel()
            starveJob?.cancel()
            seeking = false
            timeoutJob?.cancel()
            timeoutJob = null
            timeoutLeft = LoadTimeout
        }

        override fun onCleared() {
            player.release()
        }
    }
