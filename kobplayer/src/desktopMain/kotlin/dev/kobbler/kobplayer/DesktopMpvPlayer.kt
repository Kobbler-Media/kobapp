package dev.kobbler.kobplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.asCoroutineDispatcher
import java.lang.foreign.MemorySegment
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.coroutines.CoroutineContext

private fun desktopOptions(config: PlayerConfig) = buildList {
    // Drawn through the render API into the UI's textures (MpvVideoSink).
    add("vo" to if (config.audioOnly) "null" else "libmpv")
}

/** mpv through libmpv's C API (java.lang.foreign), rendering into textures the UI draws. */
internal class DesktopMpvPlayer(
    parentContext: CoroutineContext,
    config: PlayerConfig,
) : MpvPlayerBase(
    parentContext,
    config,
    desktopOptions(config),
    { Executors.newSingleThreadExecutor { Thread(it, "kobplayer-mpv").apply { isDaemon = true } }.asCoroutineDispatcher() },
    { name, body -> thread(name = name, isDaemon = true) { body() } },
), DesktopVideoPlayer {

    // State, as the UI draws whichever sink is current: each mpv has a render context of its own.
    override var video: MpvVideoSink? by mutableStateOf(null)
        private set

    override fun newClient() = DesktopMpvClient(LibMpv.newHandle())

    // The render context comes after mpv_initialize, and before any file opens.
    override fun onClientReady(client: MpvClient) {
        if (config.audioOnly) return
        client as DesktopMpvClient
        val sink = MpvVideoSink(client.handle, ::showPart) {
            client.getLong("dwidth")?.let { w -> client.getLong("dheight")?.let { h -> w.toInt() to h.toInt() } }
        }
        client.beforeClose = sink::shutdown
        video = sink
    }

    override val native: NativePlayer get() = NativePlayer.Mpv((client as DesktopMpvClient).handle)

    @Volatile
    private var decoding: VideoDecoding = if (config.hardwareAcceleration) VideoDecoding.Auto else VideoDecoding.Software

    override fun setVideoDecoding(decoding: VideoDecoding) {
        this.decoding = decoding
    }

    // mpv's deinterlacers run on VA-API's video processor for VA-API pictures, so a
    // field-coded source decodes on the GPU like any other.
    override fun hwdecFor(source: MediaSource.Url) = if (decoding == VideoDecoding.Software) "no" else "auto-safe"

    override fun awaitOutput() {
        video?.awaitContext()
    }

    override fun stop() {
        super<MpvPlayerBase>.stop()
        video?.clear()
    }

    init {
        start()
    }
}
