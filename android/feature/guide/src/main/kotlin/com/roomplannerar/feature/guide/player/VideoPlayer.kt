package com.roomplannerar.feature.guide.player

/**
 * The one video of the player screen. The screen logic sees only this, so its tests run on virtual time without a
 * network. All calls and events are on the main thread.
 */
interface VideoPlayer {
    var listener: ((VideoEvent) -> Unit)?
    val positionMs: Long

    /** Streams [url] from [positionMs]; with [play] false it loads and shows the frame without playing. */
    fun load(
        url: String,
        positionMs: Long,
        play: Boolean,
    )

    fun play()

    fun pause()

    fun seekTo(positionMs: Long)

    /** Stops loading and forgets the video. */
    fun unload()

    fun release()
}

sealed interface VideoEvent {
    data object FirstFrame : VideoEvent

    /** Waiting for data, or not any more. */
    data class Buffering(
        val buffering: Boolean,
    ) : VideoEvent

    data object Ended : VideoEvent

    data object Failed : VideoEvent

    /** The player changed it itself: its own controls, a call, another sound, headphones pulled out. */
    data class PlayWhenReady(
        val play: Boolean,
    ) : VideoEvent
}

fun interface VideoPlayerFactory {
    fun create(): VideoPlayer
}
