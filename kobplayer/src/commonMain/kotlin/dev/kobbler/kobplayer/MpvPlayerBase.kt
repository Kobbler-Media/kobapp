package dev.kobbler.kobplayer

import kotlinx.coroutines.CloseableCoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.decrementAndFetch
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.coroutines.CoroutineContext
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.time.TimeSource

private const val DuckedAmplitude = 0.3f

// A call waits for mpv's core to come round, which closing a title's decoder can hold up for a
// second or so on a TV box; one that has not answered after this is stuck.
internal const val WedgedMpvCallMs = 4_000L

private const val PlayTakesMs = 4_000L
private const val GlitchPollMs = 1_000L
private const val FrameRateProbeSettleMs = 2_000L

// A replaced title's last clock, end and length events trail in after the load that replaced
// it, up to the new one's START_FILE; they would land on the new title's resume position.
private val trailingProperties = setOf("time-pos", "duration", "eof-reached", "pause", "paused-for-cache", "disc-menu-active", "disc-top-menu")

private val observed = listOf(
    "time-pos" to MpvFormat.DOUBLE,
    "duration" to MpvFormat.DOUBLE,
    "pause" to MpvFormat.FLAG,
    "paused-for-cache" to MpvFormat.FLAG,
    "cache-buffering-state" to MpvFormat.INT64,
    "seeking" to MpvFormat.FLAG,
    "eof-reached" to MpvFormat.FLAG,
    "track-list/count" to MpvFormat.INT64,
    // Not aid and sid: those stay at auto when a disc's menu picks the track.
    "current-tracks/audio/id" to MpvFormat.INT64,
    "current-tracks/sub/id" to MpvFormat.INT64,
    "chapter-list/count" to MpvFormat.INT64,
    "chapter" to MpvFormat.INT64,
    "video-params/dw" to MpvFormat.INT64,
    "video-params/dh" to MpvFormat.INT64,
    "container-fps" to MpvFormat.DOUBLE,
    "disc-menu-active" to MpvFormat.FLAG,
    "disc-top-menu" to MpvFormat.FLAG,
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
    // Plain-text subtitles at VLC's size, letters 1/16 of the picture: this is out of 720, and
    // libass counts a face's whole line.
    "sub-font-size" to "58",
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
    private val nativeOptions: List<Pair<String, String>>,
    private val newCallThread: () -> CloseableCoroutineDispatcher,
    private val startThread: (name: String, body: () -> Unit) -> Unit,
    private val wedgedAfterMs: Long = WedgedMpvCallMs,
) : Player {

    protected val scope = CoroutineScope(parentContext + SupervisorJob(parentContext[Job]))

    // libmpv is thread-safe, but a call waits on mpv's core thread: kept off the UI, in order, and
    // moved to a fresh mpv when one never returns. Not [scope]: release() cancels that, and the
    // lane still has the release itself to run.
    private val lane: CommandLane<MpvClient> by lazy {
        CommandLane(
            scope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
            wedgedAfterMs = wedgedAfterMs,
            newEngine = ::newEngine,
            onReplaced = { stuck, fresh ->
                pendingStarts.store(0)
                adoptFreshClient(stuck, fresh)
            },
            resumeTitle = { resumeTitle() },
        )
    }
    protected val client: MpvClient get() = lane.current

    @Volatile protected var released = false
        private set

    private val replies = AtomicLong(0)
    @Volatile private var loadReply = 0L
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
    override val selectedSubtitleTrack: StateFlow<TrackInfo?> = _selectedSubtitleTrack.asStateFlow()
    private val _chapters = MutableStateFlow<List<Chapter>>(emptyList())
    override val chapters: StateFlow<List<Chapter>> = _chapters.asStateFlow()
    private val _currentChapter = MutableStateFlow<Chapter?>(null)
    override val currentChapter: StateFlow<Chapter?> = _currentChapter.asStateFlow()
    private val _playbackSpeed = MutableStateFlow(1f)
    override val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()
    private var subtitleDelayMs = 0L
    private val _aspectRatio = MutableStateFlow(AspectRatio.FIT)
    override val aspectRatio: StateFlow<AspectRatio> = _aspectRatio.asStateFlow()
    private val _videoSize = MutableStateFlow(0 to 0)
    override val videoSize: StateFlow<Pair<Int, Int>> = _videoSize.asStateFlow()

    private val disc = DiscPlayback(_durationMs)
    override val discMenu: StateFlow<DiscMenu> get() = disc.menu
    override val discTopMenu: StateFlow<Boolean> get() = disc.topMenu
    override val discPaused: StateFlow<Boolean> get() = disc.paused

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

    // The rest is the call thread's. mpv refuses a seek until the file is open, so one asked for
    // sooner is held.
    @Volatile private var openedSource: MediaSource.Url? = null
    private var fileOpen = false
    private var heldSeekMs: Long? = null
    private var frameRateProbe: Job? = null

    override val stalls: Flow<PlayerStall> get() = lane.stalls

    private val origin = TimeSource.Monotonic.markNow()
    private val trail = PlaybackTrail { origin.elapsedNow().inWholeMilliseconds }
    private val _glitches = MutableSharedFlow<PlaybackGlitch>(extraBufferCapacity = 8)
    override val glitches: Flow<PlaybackGlitch> = _glitches.asSharedFlow()
    @Volatile private var transportRequests = 0
    @Volatile private var pauseAsked = false

    init {
        scope.launch { watchFrozenClock(_state, _currentMs, _isBuffering, _error, held = { isPreloading.value || seeking || disc.runsMenus }) }
        scope.launch { _state.collect { trail.note("state ${it.name.lowercase()} at ${_currentMs.value / 1000}s") } }
        if (!config.audioOnly) scope.launch { watchForGlitches() }
    }

    /** Last thing in a platform's own init: the first mpv is built from its fields. */
    protected fun start() {
        lane
    }

    private fun newEngine(): CommandLane.Engine<MpvClient> {
        val client = newClient()
        (commonOptions + config.readAhead.mpvOptions + nativeOptions).forEach { (name, value) -> client.setOption(name, value) }
        check(client.initialize() >= 0) { "mpv failed to initialize" }
        client.requestLog(nativeLogLevel() ?: if (config.verboseLogging) "v" else "warn")
        observed.forEach { (name, format) -> client.observe(name, format, 0) }
        onClientReady(client)
        val calls = newCallThread()
        val events = EventPump(client, calls)
        startThread("kobplayer-mpv-events", events::run)
        return CommandLane.Engine(client, calls, stuckIn = { "an mpv call" }) { events.finish() }
    }

    // --- Platform ---

    /** A new mpv, not yet initialized; called again to replace one that got stuck. */
    protected abstract fun newClient(): MpvClient

    /** [client] is initialized, with no file opened and no event read yet. */
    protected open fun onClientReady(client: MpvClient) {}

    /** [fresh] has taken over from [stuck], ahead of the command that was waiting on it. */
    protected open suspend fun adoptFreshClient(stuck: MpvClient, fresh: MpvClient) {}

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

    /** A picture of the current title is on screen, after a load or a seek. */
    protected open fun onPicture() {}

    protected open fun onRelease() {}

    protected open fun nativeLogLevel(): String? = null

    // --- Calls ---

    protected fun call(block: MpvClient.() -> Unit) {
        if (!released) lane.post { guarded(block) }
    }

    private fun MpvClient.guarded(block: MpvClient.() -> Unit) {
        runCatching { block() }.onFailure { onLog(MpvLogLevel.WARN, "kobplayer", "mpv call failed: $it") }
    }

    /** Runs [block] on the call thread and waits for it; null once the player is gone. */
    protected suspend fun <T> await(block: MpvClient.() -> T): T? = lane.call { runCatching { block() }.getOrNull() }

    // --- Events ---

    private inner class EventPump(private val of: MpvClient, private val calls: CloseableCoroutineDispatcher) {
        @Volatile private var finishing = false

        /** The last call the client is given: the event thread frees it, once it has stopped waiting on it. */
        fun finish() {
            finishing = true
            of.wakeup()
        }

        fun run() {
            while (!finishing) {
                val event = of.waitEvent(-1.0) ?: continue
                // One given up on goes on about a title nobody is watching any more.
                if (of !== client) continue
                runCatching { onEvent(event) }.onFailure { onLog(MpvLogLevel.WARN, "kobplayer", "mpv event $event: $it") }
            }
            calls.close()
            of.close()
        }
    }

    private fun onEvent(event: MpvEventData) {
        when (event.id) {
            MpvEventId.START_FILE -> if (pendingStarts.decrementAndFetch() < 0) pendingStarts.store(0)
            MpvEventId.PROPERTY_CHANGE ->
                if (aboutTheLoadedTitle() || event.name !in trailingProperties) onProperty(event.name, event.value)
            MpvEventId.FILE_LOADED -> {
                if (aboutTheLoadedTitle()) call { onFileOpen() }
                refreshTracks()
                refreshChapters()
            }
            MpvEventId.PLAYBACK_RESTART -> if (aboutTheLoadedTitle()) onRestart()
            MpvEventId.END_FILE -> when (event.reason) {
                MpvEndReason.ERROR -> fail("mpv: ${event.value}")
                MpvEndReason.EOF -> if (disc.runsMenus && aboutTheLoadedTitle()) _state.value = PlayerState.FINISHED
            }
            MpvEventId.COMMAND_REPLY -> if (event.error < 0) {
                if (event.replyId == loadReply) {
                    pendingStarts.store(0)
                    fail("mpv command failed (${event.error})")
                } else {
                    trail.note("mpv refused a command (${event.error})")
                }
            }
            MpvEventId.LOG_MESSAGE -> {
                val text = (event.value as? String)?.trimEnd().orEmpty()
                if (event.reason <= MpvLogLevel.WARN) trail.note("[${event.name}] $text")
                onLog(event.reason, event.name, text)
            }
        }
    }

    private fun aboutTheLoadedTitle() = pendingStarts.load() == 0 && openedSource === loadedSource

    private fun onProperty(name: String?, value: Any?) {
        when (name) {
            "time-pos" -> (value as? Double)?.let { sec ->
                if (loadedSource == null || seeking) return
                val ms = disc.position((sec * 1000).roundToLong()) ?: return
                _currentMs.value = publishedPosition(_currentMs.value, ms)
            }
            "duration" -> if (disc.runsMenus) onDiscLength(value as? Double) else (value as? Double)?.let { sec ->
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
            "eof-reached" -> if (value == true && !disc.runsMenus) onEof()
            "disc-menu-active" -> disc.showMenu(value == true)
            "disc-top-menu" -> disc.allowTopMenu(value == true)
            "track-list/count" -> refreshTracks()
            "current-tracks/audio/id" -> _selectedAudioTrack.value = _audioTracks.value.find { it.id == value?.toString() }
            "current-tracks/sub/id" -> _selectedSubtitleTrack.value = _subtitleTracks.value.find { it.id == value?.toString() }
            "chapter-list/count" -> refreshChapters()
            "chapter" -> _currentChapter.value = (value as? Long)?.let { _chapters.value.getOrNull(it.toInt()) }
            "video-params/dw", "video-params/dh" -> updateVideoSize()
            "container-fps" -> (value as? Double)?.let { _contentFrameRate.value = contentFrameRate((it * 1000).roundToInt(), 1000) }
        }
    }

    // The disc has gone on to something else, with chapters of its own.
    private fun onDiscLength(sec: Double?) {
        _durationMs.value = ((sec ?: 0.0) * 1000).roundToLong()
        if (_durationMs.value == 0L) _currentMs.value = 0L
        updateModeSwitchAllowed()
        refreshChapters()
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
        if (!paused && _state.value == PlayerState.PAUSED) pauseAsked = false
        disc.pause(byItself = paused && !pauseAsked && !isPreloading.value)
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
        call { cropToShownPart() }
    }

    @Volatile private var shownPart = WholePicture

    /** Renders only [part] of the picture, so mpv lays its subtitles out inside it. */
    protected fun showPart(part: PictureCrop) {
        if (part == shownPart) return
        shownPart = part
        call { cropToShownPart() }
    }

    private fun MpvClient.cropToShownPart() {
        val width = getLong("video-params/w")?.toInt() ?: 0
        val height = getLong("video-params/h")?.toInt() ?: 0
        setString("video-crop", mpvVideoCrop(shownPart, width, height))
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
        disc.load(url)
        pauseAsked = false
        started = false
        seeking = false
        _state.value = PlayerState.LOADING
        _isBuffering.value = true
        _bufferPercent.value = 0f
        _currentMs.value = disc.startMs(url.startTimeSec?.let { it * 1000L }) ?: 0L
        _positionReported.value = false
        _pictureShown.value = false
        _durationMs.value = url.durationHintMs?.takeUnless { disc.runsMenus } ?: 0L
        _error.value = null
        _videoSize.value = 0 to 0
        _contentFrameRate.value = 0f
        _chapters.value = emptyList()
        _currentChapter.value = null
        updateModeSwitchAllowed()
        beforeOpen(url)
        // Whatever still holds mpv up is escaped here, with the new title going to the fresh one.
        if (!released) lane.post(holdsUpTitle = true) { getFlag("pause") }
        val paused = isPreloading.value
        call { openTitle(url, paused) }
        if (!config.audioOnly) measureFrameRate(url)
        if (!isPreloading.value) claimAudio()
    }

    private fun MpvClient.openTitle(url: MediaSource.Url, paused: Boolean, atMs: Long? = null) {
        openedSource = url
        fileOpen = false
        heldSeekMs = null
        val hwdec = hwdecFor(url)
        val options = mpvFileOptions(url, config, hwdec).filterNot { atMs != null && it.first == "start" } +
            listOfNotNull(atMs?.let { "start" to (it / 1000.0).toString() })
        pendingStarts.incrementAndFetch()
        awaitOutput()
        prepareVideoOutput(hwdec)
        applyAudioOutput()
        // Not a per-file option: mpv applies those once the file starts, over any play() sent since.
        setFlag("pause", paused)
        loadReply = replies.incrementAndFetch()
        commandAsync(loadReply, "loadfile", mpvTarget(url), "replace", "-1", mpvOptionList(options))
    }

    // On a fresh mpv that took over from one stuck mid-title, ahead of the command that was
    // waiting on it. A title still waiting to be opened opens itself.
    private fun MpvClient.resumeTitle() {
        setDouble("volume", volumePercent())
        setDouble("speed", _playbackSpeed.value.toDouble())
        setDouble("sub-delay", subtitleDelayMs / 1000.0)
        val source = loadedSource?.takeIf { it === openedSource } ?: return
        started = false
        disc.showMenu(false)
        disc.allowTopMenu(false)
        openTitle(source, paused = _state.value == PlayerState.PAUSED || isPreloading.value, atMs = disc.startMs(_currentMs.value.takeUnless { source.live }))
    }

    private fun MpvClient.onFileOpen() {
        fileOpen = true
        heldSeekMs?.let { seekFile(it) }
        heldSeekMs = null
    }

    private fun MpvClient.seekFile(ms: Long) {
        commandAsync(replies.incrementAndFetch(), "seek", (ms / 1000.0).toString(), "absolute")
    }

    // Matroska without a default duration declares no rate; mpv's own measure of it stands in.
    private fun measureFrameRate(source: MediaSource.Url) {
        frameRateProbe?.cancel()
        frameRateProbe = scope.launch {
            repeat(FrameRateProbeAttempts) {
                _state.first { it == PlayerState.PLAYING }
                delay(FrameRateProbeSettleMs)
                if (loadedSource !== source || _contentFrameRate.value > 0f) return@launch
                val fps = await { getDouble("estimated-vf-fps") } ?: return@repeat
                val rate = measuredFrameRate((fps * 1000).roundToLong(), 1_000_000)
                if (rate > 0f) _contentFrameRate.value = rate
            }
        }
    }

    private suspend fun watchForGlitches() {
        val watch = GlitchWatch()
        while (true) {
            delay(GlitchPollMs)
            val steady = _state.value == PlayerState.PLAYING && !_isBuffering.value && _playbackSpeed.value == 1f && !isPreloading.value && !seeking
            val at = _currentMs.value
            val sample = if (!steady) PictureSample(0, 0, 0, 0, steady = false, showsPicture = false) else await {
                PictureSample(
                    wallMs = origin.elapsedNow().inWholeMilliseconds,
                    clockMs = at,
                    // mpv's clock is the pictures' own: one that stands still is watchFrozenClock's.
                    displayed = at,
                    lost = (getLong("frame-drop-count") ?: 0L) + (getLong("decoder-frame-drop-count") ?: 0L),
                    steady = true,
                    showsPicture = _videoSize.value != 0 to 0,
                )
            } ?: continue
            watch.sample(sample)?.let(::report)
        }
    }

    private fun report(glitch: PlaybackGlitch) {
        if (!disc.isFault(glitch)) return
        val traced = glitch.copy(trail = trail.lines())
        onLog(MpvLogLevel.WARN, "kobplayer", "Playback glitch: ${glitch.summary()}\n" + traced.trail.joinToString("\n"))
        _glitches.tryEmit(traced)
    }

    override fun play() {
        if (loadedSource == null) return
        trail.note("play")
        claimAudio()
        resume()
        val asked = ++transportRequests
        scope.launch {
            delay(PlayTakesMs)
            if (playIgnored(asked, transportRequests, _state.value, isPreloading.value)) {
                report(PlaybackGlitch(PlaybackGlitch.Kind.PlayIgnored, _currentMs.value, "still paused ${PlayTakesMs}ms on", emptyList()))
            }
        }
    }

    protected fun resume() {
        pauseAsked = false
        val finished = _state.value == PlayerState.FINISHED
        if (finished && disc.runsMenus) {
            loadedSource?.let(::load)
            return
        }
        call {
            if (finished) command("seek", "0", "absolute")
            setFlag("pause", false)
        }
    }

    override fun pause() {
        trail.note("pause")
        transportRequests++
        pauseAsked = true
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
        disc.load(null)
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
        if (disc.idles) return
        val clamped = clampSeekTarget(ms, _durationMs.value)
        if (clamped == _currentMs.value && _positionReported.value) return
        trail.note("seek ${_currentMs.value / 1000}s -> ${clamped / 1000}s")
        _currentMs.value = clamped
        call { if (fileOpen) seekFile(clamped) else heldSeekMs = clamped }
    }

    override fun sendDiscKey(key: DiscKey) {
        if (disc.runsMenus && key.needsPlayback && _state.value == PlayerState.PAUSED) play()
        discNav(mpvDiscAction(key))
    }

    override fun pointDisc(x: Float, y: Float, press: Boolean) =
        discNav(if (press) "mouse-click" else "mouse-move", x.toString(), y.toString())

    private fun discNav(vararg action: String) {
        if (disc.runsMenus) call { commandAsync(replies.incrementAndFetch(), "discnav", *action) }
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
        val percent = volumePercent()
        call { setDouble("volume", percent) }
    }

    private fun volumePercent(): Double = if (isPreloading.value || _isMuted.value) 0.0 else
        vlcVolume(_volume.value, normalization * (if (ducked) DuckedAmplitude else 1f), maxVolume, VolumeCurve.Cubic).toDouble()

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

    override fun setSubtitleDelay(ms: Long) {
        subtitleDelayMs = ms
        call { setDouble("sub-delay", ms / 1000.0) }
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
        lane.close()
    }
}
