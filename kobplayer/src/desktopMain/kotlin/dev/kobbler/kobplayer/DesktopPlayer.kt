package dev.kobbler.kobplayer

import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.lang.foreign.MemorySegment
import java.net.URI
import java.nio.file.Paths
import java.util.concurrent.Executors
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.coroutines.CoroutineContext

/** libVLC 4 through its C API (java.lang.foreign), drawing into our own buffers. */
internal class DesktopPlayer(
    parentContext: CoroutineContext,
    config: PlayerConfig,
    vlcLogFile: String? = System.getenv("KOBPLAYER_VLC_LOG"),
) : VlcPlayer<DesktopVlcBinding>(parentContext, config) {

    private val instance = createPlayerLock.withLock {
        LibVlc.new(config.readAhead.vlcOptions + if (config.verboseLogging) listOf("-vv") else emptyList())
    }

    private val logFile = vlcLogFile?.let { VlcLogFile(instance, it) }

    internal val video: VlcVideoSink? = if (!config.audioOnly) {
        VlcVideoSink(
            onPicture = { layout ->
                pictureLayout = layout
                updateVideoSize()
            },
        )
    } else null

    // The picture can be negotiated before the track list has its aspect ratio; the size is
    // worked out again when the track catches up.
    @Volatile private var pictureLayout: FrameLayout? = null

    override fun updateVideoSize() {
        val layout = pictureLayout ?: return
        val (num, den) = binding.videoSampleAspectRatio() ?: (0 to 0)
        _videoSize.value = displaySize(layout.width, layout.height, num, den)
    }

    override val native: NativePlayer get() = NativePlayer.LibVlc(vlcPlayer, instance)

    val vlcPlayer: MemorySegment get() = binding.player

    private val gain = GainEnvelope(scope) { binding.setVolume(it) }
    internal val gainLevel: StateFlow<Int> get() = gain.level

    // Only the current player's: one taken over while stuck can still report on the title it was stuck in.
    private inner class Events : PlayerListener {
        @Volatile var binding: DesktopVlcBinding? = null
        private val current get() = binding === this@DesktopPlayer.binding

        @Volatile private var playingSeen = false
        @Volatile private var stoppingReason = -1
        @Volatile private var ready = false

        override fun mediaChanged() {
            playingSeen = false
            ready = false
        }

        override fun stopping(reason: Int) {
            stoppingReason = reason
        }

        override fun stateChanged(state: Int) {
            when (state) {
                LibVlcState.Opening -> if (current) onOpening()
                LibVlcState.Playing -> {
                    playingSeen = true
                    if (current) onPlaying()
                }
                LibVlcState.Paused -> if (current) onPaused()
                // Only a title that played and ran to its end: our own stop and an input that
                // failed to open end in Stopped too.
                LibVlcState.Stopped -> {
                    ready = false
                    if (playingSeen && stoppingReason == StoppingReasonEos && current) onStopping()
                    stoppingReason = -1
                }
                LibVlcState.Error -> if (current) onError()
            }
        }

        override fun buffering(fraction: Float) {
            if (current) onBuffering(fraction)
        }

        override fun pausable(canPause: Boolean) {
            if (current) onPausable(canPause)
        }

        override fun position(timeUs: Long, position: Double) {
            if (!current) return
            onPosition(timeUs)
            if (!ready && (timeUs > 0 || position > 0)) {
                ready = true
                // The initial volume can lose to VLC's own readiness reset.
                vlc {
                    gain.reapply()
                    if (_isMuted.value) setMute(true)
                }
            }
        }

        override fun length(lengthUs: Long) {
            if (current) onLength(lengthUs)
        }

        override fun tracksChanged() {
            if (current) onTracksChanged()
        }
    }

    override fun newEngine(): CommandLane.Engine<DesktopVlcBinding> {
        var runner: Thread? = null
        val thread = Executors.newSingleThreadExecutor { Thread(it, "kobplayer-vlc").apply { isDaemon = true; runner = this } }
        val events = Events()
        val opaque = PlayerCallbacks.register(events)
        val player = (LibVlc.playerNew.invoke(instance, PlayerCallbacks.struct, opaque) as MemorySegment)
            .takeUnless { it == MemorySegment.NULL } ?: error("libVLC did not make a player")
        val binding = DesktopVlcBinding(player).also { events.binding = it }
        video?.attach(player)
        return CommandLane.Engine(
            binding,
            thread.asCoroutineDispatcher(),
            stuckIn = { runner?.stackTrace?.take(STUCK_FRAMES)?.joinToString("\n") { "at $it" }.orEmpty() },
            unstick = { runner?.interrupt() },
        ) {
            it.release()
            video?.detach(it.player)
            PlayerCallbacks.unregister(opaque)
            thread.shutdown()
        }
    }

    init {
        scope.coroutineContext[Job]!!.invokeOnCompletion { release() }
        if (video != null) {
            scope.launch {
                _state.collect { playerState ->
                    video.renderingEnabled = playerState == PlayerState.PLAYING
                            || playerState == PlayerState.BUFFERING
                            || playerState == PlayerState.LOADING
                }
            }
        }
    }

    @Volatile
    private var decoding: VideoDecoding = if (config.hardwareAcceleration) VideoDecoding.Auto else VideoDecoding.Software

    override fun setVideoDecoding(decoding: VideoDecoding) {
        this.decoding = decoding
    }

    @Volatile private var device: DecoderDevice? = null

    internal val gpuDecodeRequested get() = device?.let { it.name != "none" } ?: false

    override fun beforeOpen(source: MediaSource.Url) {
        device = decoderDevice(source, decoding)
        gain.set(0)
    }

    override fun DesktopVlcBinding.startTitle(source: MediaSource.Url) {
        start(vlcMrl(source.url), vlcMediaOptions(source, config), device ?: decoderDevice(source, decoding))
        // New media may reset audio state; a muted preload must not leak.
        if (_isMuted.value) setMute(true)
    }

    override fun onAudible() = gain.rampTo(FADE_IN_MS, ::userVolume)

    override fun play() {
        if (_state.value == PlayerState.PLAYING) gain.rampTo(FADE_IN_MS, ::userVolume)
        super.play()
    }

    override fun fadeOutThen(pause: () -> Unit) {
        if (_state.value == PlayerState.PLAYING) gain.rampTo(FADE_OUT_MS, { 0 }, pause) else pause()
    }

    override fun onSeek(ms: Long) {
        video?.allowFrames(2)
    }

    override fun onStopped() {
        device = null
        video?.clear()
    }

    override fun setVolume(volume: Float) {
        _volume.value = volume.coerceIn(0f, maxVolume)
        applyUserGain()
    }

    override fun setNormalizationGain(gain: Float) {
        normalization = gain
        applyUserGain()
    }

    // A ramp reads the volume on every step, and a paused player sits at zero until
    // the next fade-in, so only a steady playing gain is set directly.
    private fun applyUserGain() {
        val audible = _state.value == PlayerState.PLAYING || _state.value == PlayerState.BUFFERING
        if (audible && !isPreloading.value && !gain.isRamping) gain.set(userVolume())
    }

    override fun setMuted(muted: Boolean) {
        _isMuted.value = muted
        binding.setMute(muted)
    }

    override fun setPreloading(preloading: Boolean) {
        if (isPreloading.value == preloading) return
        isPreloading.value = preloading
        if (preloading) gain.set(0) else gain.rampTo(FADE_IN_MS, ::userVolume)
    }

    override fun selectSubtitleTrack(track: TrackInfo?) {
        super.selectSubtitleTrack(track)
        val source = loadedSource ?: return
        val ordinal = _subtitleTracks.value.indexOf(track)
        // VLC can only draw subtitles into a picture the CPU decoded — reopen there.
        if (track != null && gpuDecodeRequested && ordinal >= 0) {
            load(source.copy(subtitleOrdinal = ordinal, subtitlesOff = false, startTimeSec = (_currentMs.value / 1000).toInt()))
            _selectedSubtitleTrack.value = track
        }
    }

    override suspend fun takeScreenshot(path: String) {
        vlc { snapshot(path) }
    }

    override fun release() {
        if (released) return
        released = true
        _currentMs.value = 0L
        video?.clear()
        lane.close {
            logFile?.close()
            LibVlc.release(instance)
        }
        scope.cancel()
    }

    companion object {
        private val createPlayerLock = ReentrantLock()

        // VLC's first samples after a start or an unpause land on the sink at full gain
        // and click; ramping the gain covers them. The fade-in is long enough to overlap
        // the audio sink waking up, the fade-out short enough not to read as a late pause.
        private const val FADE_IN_MS = 260L
        private const val FADE_OUT_MS = 80L
        private const val STUCK_FRAMES = 12

        // The first instance loads libVLC and its plugin cache: slow, and better done ahead.
        fun prepareLibraries() {
            createPlayerLock.withLock { LibVlc.release(LibVlc.new(emptyList())) }
        }
    }
}

// libVLC only takes "scheme://" as a location; File.toURI()'s "file:/path" is read as a
// relative path and fails to open.
internal fun vlcMrl(url: String): String =
    if (url.startsWith("file:/") && !url.startsWith("file://")) Paths.get(URI(url)).toUri().toString() else url
