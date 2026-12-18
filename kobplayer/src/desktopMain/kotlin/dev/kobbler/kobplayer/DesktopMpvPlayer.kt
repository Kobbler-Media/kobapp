package dev.kobbler.kobplayer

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
internal class DesktopMpvPlayer private constructor(
    parentContext: CoroutineContext,
    config: PlayerConfig,
    private val client: DesktopMpvClient,
) : MpvPlayerBase(
    parentContext,
    config,
    client,
    desktopOptions(config),
    Executors.newSingleThreadExecutor { Thread(it, "kobplayer-mpv").apply { isDaemon = true } }.asCoroutineDispatcher(),
    { name, body -> thread(name = name, isDaemon = true) { body() } },
), DesktopVideoPlayer {

    constructor(parentContext: CoroutineContext, config: PlayerConfig) :
        this(parentContext, config, DesktopMpvClient(LibMpv.newHandle()))

    override val video: MpvVideoSink? = if (config.audioOnly) null else MpvVideoSink(client.handle) {
        client.getLong("dwidth")?.let { w -> client.getLong("dheight")?.let { h -> w.toInt() to h.toInt() } }
    }

    init {
        video?.let { sink -> client.beforeClose = sink::shutdown }
    }

    override val native: NativePlayer get() = NativePlayer.Mpv(client.handle)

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
}
