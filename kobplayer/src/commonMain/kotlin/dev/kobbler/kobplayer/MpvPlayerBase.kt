package dev.kobbler.kobplayer

import kotlinx.coroutines.CloseableCoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.decrementAndFetch
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.coroutines.CoroutineContext
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val DuckedAmplitude = 0.3f

// A replaced title's last clock, end and length events trail in after the load that replaced
// it, up to the new one's START_FILE; they would land on the new title's resume position.
private val trailingProperties = setOf("time-pos", "duration", "eof-reached", "pause", "paused-for-cache")

private val observed = listOf(
    "time-pos" to MpvFormat.DOUBLE,
    "duration" to MpvFormat.DOUBLE,
    "pause" to MpvFormat.FLAG,
    "paused-for-cache" to MpvFormat.FLAG,
    "cache-buffering-state" to MpvFormat.INT64,
    "seeking" to MpvFormat.FLAG,
    "eof-reached" to MpvFormat.FLAG,
    "track-list/count" to MpvFormat.INT64,
    "aid" to MpvFormat.STRING,
    "sid" to MpvFormat.STRING,
    "chapter-list/count" to MpvFormat.INT64,
    "chapter" to MpvFormat.INT64,
    "video-params/dw" to MpvFormat.INT64,
    "video-params/dh" to MpvFormat.INT64,
    "container-fps" to MpvFormat.DOUBLE,
    "sub-text" to MpvFormat.STRING,
    "current-tracks/sub/codec" to MpvFormat.STRING,
)

private val commonOptions = listOf(
    "config" to "no",
    "terminal" to "no",
    "input-default-bindings" to "no",
    "input-vo-keyboard" to "no",
    "osd-level" to "0",
    "idle" to "yes",
    // The end of a title holds its last frame and reports eof-reached, rather than unloading.
    "keep-open" to "yes",
    "force-window" to "no",
    // The UI shapes the picture's frame, crop and aspect mode included; mpv fills it.
    "keepaspect" to "no",
    "volume-max" to "200",
    "cache" to "yes",
)

/**
 * What an mpv player does with its [MpvClient], the same on every platform: the state its events
 * and observed properties drive, loading, transport, tracks, chapters and volume. A platform adds
 * its native options, its video output and its audio routing.
 */
@OptIn(ExperimentalAtomicApi::class, ExperimentalCoroutinesApi::class)
internal abstract class MpvPlayerBase(
    parentContext: CoroutineContext,
    protected val config: PlayerConfig,
    private val client: MpvClient,
    nativeOptions: List<Pair<String, String>>,
    // libmpv is thread-safe, but a call waits on mpv's core thread: kept off the UI, in order.
    // It is also where the player is freed, so nothing reaches a freed one.
    private val calls: CloseableCoroutineDispatcher,
    startThread: (name: String, body: () -> Unit) -> Unit,
) : Player {

    protected val scope = CoroutineScope(parentContext + SupervisorJob(parentContext[Job]))
    private val callScope = CoroutineScope(calls + SupervisorJob())
    @Volatile private var closed = false
    @Volatile protected var released = false
        private set
    @Volatile private var closing = false

    private val replies = AtomicLong(0)
    private val pendingStarts = AtomicInt(0)

    // --- State ---

    protected val _state = MutableStateFlow(PlayerState.IDLE)
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    override val isPlaying: StateFlow<Boolean> = MutableStateFlow(false).also { sf ->
        scope.launch { _state.map { it == PlayerState.PLAYING }.distinctUntilChanged().collect { sf.value = it } }
    }

    private val _currentMs = MutableStateFlow(0L)
    override val currentMs: StateFlow<Long> = _currentMs.asStateFlow()
    private val _positionReported = MutableStateFlow(false)
    override val positionReported: StateFlow<Boolean> = _positionReported.asStateFlow()
    private val _pictureShown = MutableStateFlow(false)
    override val pictureShown: StateFlow<Boolean> = _pictureShown.asStateFlow()
    private val _durationMs = MutableStateFlow(0L)
    override val durationMs: StateFlow<Long> = _durationMs.asStateFlow()
    private val _error = MutableStateFlow<Throwable?>(null)
    override val error: StateFlow<Throwable?> = _error.asStateFlow()
    private val _isBuffering = MutableStateFlow(false)
    override val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()
    private val _bufferPercent = MutableStateFlow(0f)
    override val bufferPercent: StateFlow<Float> = _bufferPercent.asStateFlow()
    private val _volume = MutableStateFlow(1f)
    override val volume: StateFlow<Float> = _volume.asStateFlow()
    override val maxVolume: Float = 2f
    protected val _isMuted = MutableStateFlow(false)
    override val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()
    private val _audioTracks = MutableStateFlow<List<TrackInfo>>(emptyList())
    override val audioTracks: StateFlow<List<TrackInfo>> = _audioTracks.asStateFlow()
    private val _selectedAudioTrack = MutableStateFlow<TrackInfo?>(null)
    override val selectedAudioTrack: StateFlow<TrackInfo?> = _selectedAudioTrack.asStateFlow()
    private val _subtitleTracks = MutableStateFlow<List<TrackInfo>>(emptyList())
    override val subtitleTracks: StateFlow<List<TrackInfo>> = _subtitleTracks.asStateFlow()
    private val _selectedSubtitleTrack = MutableStateFlow<TrackInfo?>(null)
    private val _subtitleText = MutableStateFlow<String?>(null)
    override val subtitleText: StateFlow<String?> = _subtitleText.asStateFlow()
    override val selectedSubtitleTrack: StateFlow<TrackInfo?> = _selectedSubtitleTrack.asStateFlow()
    private val _chapters = MutableStateFlow<List<Chapter>>(emptyList())
    override val chapters: StateFlow<List<Chapter>> = _chapters.asStateFlow()
    private val _currentChapter = MutableStateFlow<Chapter?>(null)
    override val currentChapter: StateFlow<Chapter?> = _currentChapter.asStateFlow()
    private val _playbackSpeed = MutableStateFlow(1f)
    override val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()
    private val _aspectRatio = MutableStateFlow(AspectRatio.FIT)
    override val aspectRatio: StateFlow<AspectRatio> = _aspectRatio.asStateFlow()
    private val _videoSize = MutableStateFlow(0 to 0)
    override val videoSize: StateFlow<Pair<Int, Int>> = _videoSize.asStateFlow()

    private val _contentFrameRate = MutableStateFlow(0f)
    val contentFrameRate: StateFlow<Float> = _contentFrameRate.asStateFlow()
    private val _modeSwitchAllowed = MutableStateFlow(false)
    val modeSwitchAllowed: StateFlow<Boolean> = _modeSwitchAllowed.asStateFlow()
    private val _matchDisplayRefresh = MutableStateFlow(false)
    val matchDisplayRefresh: StateFlow<Boolean> = _matchDisplayRefresh.asStateFlow()
    private val _pictureCrop = MutableStateFlow<PictureCrop?>(null)
    val pictureCrop: StateFlow<PictureCrop?> = _pictureCrop.asStateFlow()

    @Volatile protected var loadedSource: MediaSource.Url? = null
        private set
    @Volatile private var started = false
    @Volatile private var seeking = false
    protected val isPreloading = MutableStateFlow(false)
    private var normalization = 1f
    private var ducked = false
    @Volatile private var audioOutputMode = AudioOutputMode.AUTO

    init {
        (commonOptions + ("demuxer-max-bytes" to "${config.readAhead.bufferKb}KiB") + nativeOptions)
            .forEach { (name, value) -> client.setOption(name, value) }
        check(client.initialize() >= 0) { "mpv failed to initialize" }
        client.requestLog(nativeLogLevel() ?: if (config.verboseLogging) "v" else "warn")
        observed.forEach { (name, format) -> client.observe(name, format, 0) }
        startThread("kobplayer-mpv-events") { pumpEvents() }
    }

    // --- Platform ---

    /** mpv's hwdec for [source] on this platform. */
    protected abstract fun hwdecFor(source: MediaSource.Url): String

    /** The bitstream formats the current audio sink takes, as an [encodingMask]. */
    protected open fun passthroughMask(): Long = 0L

    protected open fun onLog(level: Int, prefix: String?, text: String) = println("kobplayer [$prefix] $text")

    /** Playback is about to be heard: take the audio focus, where the platform has one. */
    protected open fun claimAudio() {}

    protected open fun releaseAudio() {}

    protected open fun beforeOpen(source: MediaSource.Url) {}

    /** On the call thread, just before loadfile: an output that mpv must have before it opens a file. */
    protected open fun awaitOutput() {}

    /** On mpv's thread, before each load: the output for pictures decoded with [hwdec]. */
    protected open fun MpvClient.prepareVideoOutput(hwdec: String) {}

    protected open fun onSubtitleCodec(codec: String?) {}

    /** Whether [subtitleText] carries a text track's subtitles, mpv drawing none itself. */
    protected open fun appDrawsSubtitleText(): Boolean = false

    /** A picture of the current title is on screen, after a load or a seek. */
    protected open fun onPicture() {}

    protected open fun onRelease() {}

    protected open fun nativeLogLevel(): String? = null

    // --- Calls ---

    protected fun call(block: MpvClient.() -> Unit) {
        if (!released) onClient(block)
    }

    private fun onClient(block: MpvClient.() -> Unit) {
        callScope.launch {
            if (!closed) runCatching { client.block() }.onFailure { onLog(MpvLogLevel.WARN, "kobplayer", "mpv call failed: $it") }
        }
    }

    /** Runs [block] on the call thread and waits for it; null once the player is gone. */
    protected suspend fun <T> await(block: MpvClient.() -> T): T? =
        withContext(calls) { if (closed) null else runCatching { client.block() }.getOrNull() }

    // --- Events ---

    private fun pumpEvents() {
        while (!closing) {
            val event = client.waitEvent(-1.0) ?: continue
            if (event.id == MpvEventId.SHUTDOWN) break
            runCatching { onEvent(event) }.onFailure { onLog(MpvLogLevel.WARN, "kobplayer", "mpv event $event: $it") }
        }
        onClient {
            closed = true
            close()
        }
        callScope.launch { calls.close() }
    }

    private fun onEvent(event: MpvEventData) {
        when (event.id) {
            MpvEventId.START_FILE -> if (pendingStarts.decrementAndFetch() < 0) pendingStarts.store(0)
            MpvEventId.PROPERTY_CHANGE ->
                if (pendingStarts.load() == 0 || event.name !in trailingProperties) onProperty(event.name, event.value)
            MpvEventId.FILE_LOADED -> {
                refreshTracks()
                refreshChapters()
            }
            MpvEventId.PLAYBACK_RESTART -> onRestart()
            MpvEventId.END_FILE -> if (event.reason == MpvEndReason.ERROR) fail("mpv: ${event.value}")
            MpvEventId.COMMAND_REPLY -> if (event.error < 0) {
                pendingStarts.store(0)
                fail("mpv command failed (${event.error})")
            }
            MpvEventId.LOG_MESSAGE -> onLog(event.reason, event.name, (event.value as? String)?.trimEnd().orEmpty())
        }
    }

    private fun onProperty(name: String?, value: Any?) {
        when (name) {
            "time-pos" -> (value as? Double)?.let { sec ->
                if (loadedSource == null || seeking) return
                _currentMs.value = publishedPosition(_currentMs.value, (sec * 1000).roundToLong())
            }
            "duration" -> (value as? Double)?.let { sec ->
                _durationMs.value = publishedLength(_durationMs.value, maxOf((sec * 1000).roundToLong(), loadedSource?.durationHintMs ?: 0L))
                updateModeSwitchAllowed()
            }
            "pause" -> (value as? Boolean)?.let(::onPause)
            "paused-for-cache" -> (value as? Boolean)?.let { stalled ->
                if (!started) return
                _isBuffering.value = stalled
                _state.value = stateOnBuffering(_state.value, full = !stalled)
            }
            "cache-buffering-state" -> (value as? Long)?.let { _bufferPercent.value = (it / 100f).coerceIn(0f, 1f) }
            "seeking" -> seeking = value == true
            "eof-reached" -> if (value == true) onEof()
            "track-list/count" -> refreshTracks()
            "aid" -> _selectedAudioTrack.value = _audioTracks.value.find { it.id == value }
            "sid" -> _selectedSubtitleTrack.value = _subtitleTracks.value.find { it.id == value }
            "chapter-list/count" -> refreshChapters()
            "chapter" -> _currentChapter.value = (value as? Long)?.let { _chapters.value.getOrNull(it.toInt()) }
            "video-params/dw", "video-params/dh" -> updateVideoSize()
            "container-fps" -> (value as? Double)?.let { _contentFrameRate.value = contentFrameRate((it * 1000).roundToInt(), 1000) }
            "sub-text" -> _subtitleText.value = (value as? String)?.takeIf { it.isNotBlank() && appDrawsSubtitleText() }
            "current-tracks/sub/codec" -> onSubtitleCodec(value as? String)
        }
    }

    // mpv raises it once the first picture after a load or seek is on screen.
    private fun onRestart() {
        if (loadedSource == null) return
        started = true
        _positionReported.value = true
        _pictureShown.value = true
        onPicture()
        _isBuffering.value = false
        _bufferPercent.value = 1f
        _state.value = if (client.getFlag("pause") == true) PlayerState.PAUSED else PlayerState.PLAYING
    }

    private fun onPause(paused: Boolean) {
        if (!started || _state.value !in setOf(PlayerState.PLAYING, PlayerState.PAUSED, PlayerState.BUFFERING)) return
        _state.value = when {
            paused -> PlayerState.PAUSED
            _isBuffering.value -> PlayerState.BUFFERING
            else -> PlayerState.PLAYING
        }
    }

    // A stream that drops out ends like one that ran out: only its length tells them apart.
    private fun onEof() {
        val source = loadedSource ?: return
        val next = stateOnStopping(_state.value, requested = false, _currentMs.value, _durationMs.value, source.live)
        if (next == PlayerState.ERROR) _error.value = StreamStoppedShort(_currentMs.value, _durationMs.value, source.live)
        _state.value = next
    }

    protected fun fail(message: String) {
        if (loadedSource == null) return
        _error.value = RuntimeException(message)
        _state.value = PlayerState.ERROR
        _isBuffering.value = false
    }

    private class Track(val type: String?, val id: String, val title: String?, val lang: String?, val selected: Boolean)

    private fun refreshTracks() {
        val count = client.getLong("track-list/count")?.toInt() ?: 0
        val tracks = (0 until count).map { i ->
            Track(
                type = client.getString("track-list/$i/type"),
                id = client.getLong("track-list/$i/id")?.toString().orEmpty(),
                title = client.getString("track-list/$i/title"),
                lang = client.getString("track-list/$i/lang"),
                selected = client.getFlag("track-list/$i/selected") == true,
            )
        }
        fun of(type: String) = tracks.filter { it.type == type }
        fun List<Track>.infos() = mapIndexed { n, t ->
            TrackInfo(t.id, listOfNotNull(t.title, t.lang).joinToString(" · ").ifEmpty { "Track ${n + 1}" }, t.lang)
        }
        val audio = of("audio")
        val subtitles = of("sub")
        _audioTracks.value = audio.infos()
        _selectedAudioTrack.value = _audioTracks.value.getOrNull(audio.indexOfFirst { it.selected })
        _subtitleTracks.value = subtitles.infos()
        _selectedSubtitleTrack.value = _subtitleTracks.value.getOrNull(subtitles.indexOfFirst { it.selected })
        updateVideoSize()
    }

    private fun refreshChapters() {
        val count = client.getLong("chapter-list/count")?.toInt() ?: 0
        val starts = (0 until count).map { client.getString("chapter-list/$it/title") to (client.getDouble("chapter-list/$it/time") ?: 0.0) }
        _chapters.value = mpvChapters(starts, _durationMs.value)
    }

    private fun updateVideoSize() {
        val width = client.getLong("video-params/dw")?.toInt() ?: 0
        val height = client.getLong("video-params/dh")?.toInt() ?: 0
        if (width > 0 && height > 0) _videoSize.value = width to height
    }

    private fun updateModeSwitchAllowed() {
        _modeSwitchAllowed.value = worthAModeSwitch(_durationMs.value, loadedSource?.live == true)
    }

    // --- Commands ---

    override fun load(source: MediaSource) {
        val url = when (source) {
            is MediaSource.Url -> source
        }
        loadedSource = url
        started = false
        seeking = false
        _state.value = PlayerState.LOADING
        _isBuffering.value = true
        _bufferPercent.value = 0f
        _currentMs.value = url.startTimeSec?.let { it * 1000L } ?: 0L
        _positionReported.value = false
        _pictureShown.value = false
        _durationMs.value = url.durationHintMs ?: 0L
        _error.value = null
        _videoSize.value = 0 to 0
        _contentFrameRate.value = 0f
        _chapters.value = emptyList()
        _currentChapter.value = null
        updateModeSwitchAllowed()
        beforeOpen(url)
        val hwdec = hwdecFor(url)
        val options = mpvOptionList(mpvFileOptions(url, config, hwdec))
        _subtitleText.value = null
        val paused = isPreloading.value
        pendingStarts.incrementAndFetch()
        call {
            awaitOutput()
            prepareVideoOutput(hwdec)
            applyAudioOutput()
            // Not a per-file option: mpv applies those once the file starts, over any play() sent since.
            setFlag("pause", paused)
            commandAsync(replies.incrementAndFetch(), "loadfile", mpvTarget(url), "replace", "-1", options)
        }
        if (!isPreloading.value) claimAudio()
    }

    override fun play() {
        if (loadedSource == null) return
        claimAudio()
        resume()
    }

    protected fun resume() {
        val finished = _state.value == PlayerState.FINISHED
        call {
            if (finished) command("seek", "0", "absolute")
            setFlag("pause", false)
        }
    }

    override fun pause() {
        call { setFlag("pause", true) }
    }

    override fun togglePlayPause() {
        when (playPauseIntent(_state.value)) {
            PlayPauseIntent.Play -> play()
            PlayPauseIntent.Pause -> pause()
            PlayPauseIntent.None -> {}
        }
    }

    override fun stop() {
        loadedSource = null
        started = false
        call { command("stop") }
        _state.value = PlayerState.IDLE
        _currentMs.value = 0L
        _positionReported.value = false
        _pictureShown.value = false
        _durationMs.value = 0L
        _isBuffering.value = false
        _bufferPercent.value = 0f
        releaseAudio()
    }

    override fun seekTo(ms: Long) {
        val clamped = clampSeekTarget(ms, _durationMs.value)
        if (clamped == _currentMs.value && _positionReported.value) return
        _currentMs.value = clamped
        call { commandAsync(replies.incrementAndFetch(), "seek", (clamped / 1000.0).toString(), "absolute") }
    }

    override fun skip(deltaMs: Long) = seekTo(clampSeekTarget(_currentMs.value + deltaMs, _durationMs.value))

    override fun setVolume(volume: Float) {
        _volume.value = volume.coerceIn(0f, maxVolume)
        applyVolume()
    }

    override fun setMuted(muted: Boolean) {
        _isMuted.value = muted
        applyVolume()
        if (!muted) claimAudio()
    }

    override fun setNormalizationGain(gain: Float) {
        normalization = gain
        applyVolume()
    }

    override fun volumeUp(step: Float) = setVolume(_volume.value + step)
    override fun volumeDown(step: Float) = setVolume(_volume.value - step)

    protected fun duck(ducked: Boolean) {
        this.ducked = ducked
        applyVolume()
    }

    // mpv's softvol is cubic, as libVLC's is.
    private fun applyVolume() {
        val percent = if (isPreloading.value || _isMuted.value) 0 else
            vlcVolume(_volume.value, normalization * (if (ducked) DuckedAmplitude else 1f), maxVolume, VolumeCurve.Cubic)
        call { setDouble("volume", percent.toDouble()) }
    }

    override fun setPlaybackSpeed(speed: Float) {
        _playbackSpeed.value = speed
        call { setDouble("speed", speed.toDouble()) }
    }

    override fun selectAudioTrack(track: TrackInfo?) {
        _selectedAudioTrack.value = track
        call { setString("aid", track?.id ?: "no") }
    }

    override fun selectSubtitleTrack(track: TrackInfo?) {
        _selectedSubtitleTrack.value = track
        call { setString("sid", track?.id ?: "no") }
    }

    override fun setChapter(chapter: Chapter) {
        val index = _chapters.value.indexOf(chapter)
        if (index < 0) return
        _currentChapter.value = chapter
        call { setLong("chapter", index.toLong()) }
    }

    override fun setAspectRatio(ratio: AspectRatio) {
        _aspectRatio.value = ratio
    }

    override fun setPictureCrop(crop: PictureCrop?) {
        _pictureCrop.value = crop
    }

    override fun setMatchDisplayRefresh(enabled: Boolean) {
        _matchDisplayRefresh.value = enabled
    }

    override fun setAudioOutputMode(mode: AudioOutputMode) {
        audioOutputMode = mode
        call { applyAudioOutput() }
    }

    protected fun MpvClient.applyAudioOutput() {
        val output = mpvAudioOutput(audioOutputMode, passthroughMask())
        setString("audio-spdif", output.spdif)
        setString("audio-channels", output.channels)
    }

    override fun setPreloading(preloading: Boolean) {
        val was = isPreloading.value
        isPreloading.value = preloading
        if (preloading) {
            if (loadedSource != null) call { setFlag("pause", true) }
            applyVolume()
        } else if (was) {
            applyVolume()
            if (!_isMuted.value) claimAudio()
        }
    }

    override suspend fun takeScreenshot(path: String) {}

    override fun release() {
        if (released) return
        released = true
        scope.cancel()
        onRelease()
        releaseAudio()
        closing = true
        onClient { wakeup() }
    }
}
