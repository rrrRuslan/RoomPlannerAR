package com.roomplannerar.feature.guide

import com.roomplannerar.feature.guide.player.VideoEvent
import com.roomplannerar.feature.guide.player.VideoPlayer

/** Records what the screen asks for; the test says what the video does. */
internal class FakeVideoPlayer : VideoPlayer {
    data class Load(
        val url: String,
        val positionMs: Long,
        val play: Boolean,
    )

    override var listener: ((VideoEvent) -> Unit)? = null
    override var positionMs = 0L

    val loads = mutableListOf<Load>()
    var playing = false
    var loaded = false
    var released = false

    override fun load(
        url: String,
        positionMs: Long,
        play: Boolean,
    ) {
        loads += Load(url, positionMs, play)
        this.positionMs = positionMs
        playing = play
        loaded = true
    }

    override fun play() {
        playing = true
    }

    override fun pause() {
        playing = false
    }

    override fun seekTo(positionMs: Long) {
        this.positionMs = positionMs
    }

    var lastFrames = 0

    override fun showLastFrame() {
        lastFrames++
    }

    override fun unload() {
        playing = false
        loaded = false
        positionMs = 0
    }

    override fun release() {
        released = true
    }

    fun send(event: VideoEvent) {
        listener?.invoke(event)
    }

    fun frame() = send(VideoEvent.FirstFrame)

    fun buffering(buffering: Boolean) = send(VideoEvent.Buffering(buffering))
}
