package dev.kobbler.kobplayer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.SurfaceHolder
import android.view.SurfaceView
import dev.kobbler.mpv.Mpv
import dev.kobbler.mpv.MpvEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.coroutines.CoroutineContext
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// A paused title that cannot seek never redraws; the held frame must still go eventually.
private const val PictureReturnTimeoutMs = 3_000L

// The surface is destroyed as soon as surfaceDestroyed returns, so mpv is let go of it first.
private const val SurfaceReleaseWaitMs = 2_000L

private const val DuckedAmplitude = 0.3f

private val trailingProperties = setOf("time-pos", "duration", "eof-reached", "pause", "paused-for-cache")

private val observed = listOf(
    "time-pos" to Mpv.FORMAT_DOUBLE,
    "duration" to Mpv.FORMAT_DOUBLE,
    "pause" to Mpv.FORMAT_FLAG,
    "paused-for-cache" to Mpv.FORMAT_FLAG,
    "cache-buffering-state" to Mpv.FORMAT_INT64,
    "seeking" to Mpv.FORMAT_FLAG,
    "eof-reached" to Mpv.FORMAT_FLAG,
    "track-list/count" to Mpv.FORMAT_INT64,
    "aid" to Mpv.FORMAT_STRING,
    "sid" to Mpv.FORMAT_STRING,
    "chapter-list/count" to Mpv.FORMAT_INT64,
    "chapter" to Mpv.FORMAT_INT64,
    "video-params/dw" to Mpv.FORMAT_INT64,
    "video-params/dh" to Mpv.FORMAT_INT64,
    "container-fps" to Mpv.FORMAT_DOUBLE,
)

/** mpv through kobmpv's libmpv, drawing into the app's own surfaces. */
internal class MpvPlayer(
    private val context: Context,
    parentContext: CoroutineContext,
    private val config: PlayerConfig,
) : SurfacePlayer {

    private val scope = CoroutineScope(parentContext + SupervisorJob(parentContext[Job]))

    // libmpv is thread-safe, but a call waits on mpv's core thread: kept off main, in order.
    // It is also where the player is freed, so nothing reaches a freed one.
    private val calls = Executors.newSingleThreadExecutor { Thread(it, "kobplayer-mpv").apply { isDaemon = true } }
    @Volatile private var closed = false
    @Volatile private var released = false

    private val mpv = Mpv(context).apply {
        val fonts = mpvFonts(context)
        listOf(
            "config" to "no",
            "terminal" to "no",
            "input-default-bindings" to "no",
            "input-vo-keyboard" to "no",
            "osd-level" to "0",
            "idle" to "yes",
            // The end of a title holds its last frame and reports eof-reached, rather than unloading.
            "keep-open" to "yes",
            "force-window" to "no",
            // Until a surface arrives; an Android vo opened without one takes the video track down with it.
            "vo" to "null",
            "gpu-context" to "android",
            "opengl-es" to "yes",
            // VideoFrameLayout shapes the surface to the picture, crop and aspect mode included.
            "keepaspect" to "no",
            "hwdec-codecs" to "all",
            "ao" to "audiotrack",
            "volume-max" to "200",
            "cache" to "yes",
            "demuxer-max-bytes" to "${config.readAhead.bufferKb}KiB",
            "sub-font-provider" to "none",
            "sub-fonts-dir" to fonts.dir.path,
            "sub-font" to fonts.family,
            "tls-verify" to "yes",
            "tls-ca-file" to mpvCaFile(context).path,
        ).forEach { (name, value) -> setOption(name, value) }
        check(initialize() >= 0) { "mpv failed to initialize" }
        val verbose = config.verboseLogging || Log.isLoggable("kobplayer", Log.VERBOSE)
        requestLog(if (verbose) "v" else "warn")
        observed.forEach { (name, format) -> observe(name, format, 0) }
    }

    private val replies = AtomicLong()

    private fun onMpv(block: Mpv.() -> Unit) {
        runCatching {
            calls.execute { if (!closed) runCatching { mpv.block() }.onFailure { Log.w("kobplayer", "mpv call failed", it) } }
        }
    }

    private fun call(block: Mpv.() -> Unit) {
        if (!released) onMpv(block)
    }

    // --- State ---

    private val _state = MutableStateFlow(PlayerState.IDLE)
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
    private val _isMuted = MutableStateFlow(false)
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
    private val _aspectRatio = MutableStateFlow(AspectRatio.FIT)
    override val aspectRatio: StateFlow<AspectRatio> = _aspectRatio.asStateFlow()
    private val _videoSize = MutableStateFlow(0 to 0)
    override val videoSize: StateFlow<Pair<Int, Int>> = _videoSize.asStateFlow()

    override val decodedPicture: StateFlow<DecodedPicture?> = MutableStateFlow(null)
    private val _contentFrameRate = MutableStateFlow(0f)
    override val contentFrameRate: StateFlow<Float> = _contentFrameRate.asStateFlow()
    private val _modeSwitchAllowed = MutableStateFlow(false)
    override val modeSwitchAllowed: StateFlow<Boolean> = _modeSwitchAllowed.asStateFlow()
    private val _matchDisplayRefresh = MutableStateFlow(false)
    override val matchDisplayRefresh: StateFlow<Boolean> = _matchDisplayRefresh.asStateFlow()
    private val _pictureCrop = MutableStateFlow<PictureCrop?>(null)
    override val pictureCrop: StateFlow<PictureCrop?> = _pictureCrop.asStateFlow()
    private val _pictureReturns = MutableStateFlow(0)
    override val pictureReturns: StateFlow<Int> = _pictureReturns.asStateFlow()
    override val surfaceEpoch: StateFlow<Int> = MutableStateFlow(0)
    // mpv draws subtitles into the picture itself.
    override var subtitlesView: SurfaceView? = null
    private val _videoOutputReady = MutableStateFlow(config.audioOnly)
    override val videoOutputReady: StateFlow<Boolean> = _videoOutputReady.asStateFlow()

    override val native: NativePlayer get() = NativePlayer.Mpv(mpv)

    @Volatile private var loadedSource: MediaSource.Url? = null
    // A replaced title's last clock, end and length events trail in after the load that replaced
    // it, up to the new one's START_FILE; they would land on the new title's resume position.
    private val pendingStarts = AtomicInteger()
    @Volatile private var started = false
    @Volatile private var seeking = false
    @Volatile private var awaitingPicture = false
    private var pictureTimeout: Job? = null
    private val isPreloading = MutableStateFlow(false)
    private var normalization = 1f
    private var ducked = false
    @Volatile private var audioOutputMode = AudioOutputMode.AUTO

    init {
        if (!config.audioOnly) DeviceFieldDecode.selfTestIfUnknown(context)
    }

    // --- Events ---

    @Volatile private var closing = false

    private val events = thread(name = "kobplayer-mpv-events", isDaemon = true) {
        while (!closing) {
            val event = mpv.waitEvent(-1.0) ?: continue
            if (event.id == MpvEvent.SHUTDOWN) break
            runCatching { onEvent(event) }.onFailure { Log.w("kobplayer", "mpv event $event", it) }
        }
        onMpv {
            closed = true
            close()
        }
        calls.shutdown()
    }

    private fun onEvent(event: MpvEvent) {
        when (event.id) {
            MpvEvent.START_FILE -> pendingStarts.updateAndGet { (it - 1).coerceAtLeast(0) }
            MpvEvent.PROPERTY_CHANGE -> if (pendingStarts.get() == 0 || event.name !in trailingProperties) onProperty(event.name, event.value)
            MpvEvent.FILE_LOADED -> {
                refreshTracks()
                refreshChapters()
            }
            MpvEvent.PLAYBACK_RESTART -> onRestart()
            MpvEvent.END_FILE -> if (event.reason == MpvEvent.END_ERROR) fail("mpv: ${event.value}")
            MpvEvent.COMMAND_REPLY -> if (event.error < 0) {
                pendingStarts.set(0)
                fail("mpv command failed (${event.error})")
            }
            MpvEvent.LOG_MESSAGE -> log(event)
        }
    }

    private fun onProperty(name: String?, value: Any?) {
        when (name) {
            "time-pos" -> (value as? Double)?.let { sec ->
                if (loadedSource == null || seeking) return
                _currentMs.value = publishedPosition(_currentMs.value, (sec * 1000).roundToLong())
            }
            "duration" -> (value as? Double)?.let { sec ->
                _durationMs.value = maxOf((sec * 1000).roundToLong(), loadedSource?.durationHintMs ?: 0L)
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
        }
    }

    // mpv raises it once the first picture after a load or seek is on screen.
    private fun onRestart() {
        if (loadedSource == null) return
        started = true
        _positionReported.value = true
        _pictureShown.value = true
        if (awaitingPicture) markPictureReturned()
        _isBuffering.value = false
        _bufferPercent.value = 1f
        _state.value = if (mpv.getFlag("pause") == true) PlayerState.PAUSED else PlayerState.PLAYING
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
        if (loadedSource == null) return
        val next = stateOnStopping(_state.value, requested = false, _currentMs.value, _durationMs.value, loadedSource?.live == true)
        if (next == PlayerState.ERROR) _error.value = StreamStoppedShort(_currentMs.value, _durationMs.value, loadedSource?.live == true)
        _state.value = next
    }

    private fun fail(message: String) {
        if (loadedSource == null) return
        _error.value = RuntimeException(message)
        _state.value = PlayerState.ERROR
        _isBuffering.value = false
    }

    private fun log(event: MpvEvent) {
        val line = "[${event.name}] ${(event.value as? String)?.trimEnd()}"
        when {
            event.reason <= 20 -> Log.e("kobplayer", line)
            event.reason <= 30 -> Log.w("kobplayer", line)
            event.reason <= 40 -> Log.i("kobplayer", line)
            else -> Log.d("kobplayer", line)
        }
    }

    private class Track(val type: String?, val id: String, val title: String?, val lang: String?, val selected: Boolean)

    private fun refreshTracks() {
        val count = mpv.getLong("track-list/count")?.toInt() ?: 0
        val tracks = (0 until count).map { i ->
            Track(
                type = mpv.getString("track-list/$i/type"),
                id = mpv.getLong("track-list/$i/id")?.toString().orEmpty(),
                title = mpv.getString("track-list/$i/title"),
                lang = mpv.getString("track-list/$i/lang"),
                selected = mpv.getFlag("track-list/$i/selected") == true,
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
        val count = mpv.getLong("chapter-list/count")?.toInt() ?: 0
        val starts = (0 until count).map { mpv.getString("chapter-list/$it/title") to (mpv.getDouble("chapter-list/$it/time") ?: 0.0) }
        _chapters.value = mpvChapters(starts, _durationMs.value)
    }

    private fun updateVideoSize() {
        val width = mpv.getLong("video-params/dw")?.toInt() ?: 0
        val height = mpv.getLong("video-params/dh")?.toInt() ?: 0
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
        awaitingPicture = true
        givePictureUpLater()
        if (url.discPlaylist != null) {
            fail("mpv opens no disc images: the server should have remuxed playlist ${url.discPlaylist}")
            return
        }
        val hwdec = mpvHwdec(config.hardwareAcceleration, url.fieldCoded, DeviceFieldDecode.verdict(context))
        val options = mpvOptionList(mpvFileOptions(url, config, hwdec, paused = isPreloading.value))
        pendingStarts.incrementAndGet()
        call {
            applyAudioOutput()
            commandAsync(replies.incrementAndGet(), "loadfile", url.url, "replace", "-1", options)
        }
        if (!isPreloading.value) requestAudioFocus()
    }

    override fun play() {
        if (loadedSource == null) return
        focusResume.forget()
        requestAudioFocus()
        resume()
    }

    private fun resume() {
        val finished = _state.value == PlayerState.FINISHED
        call {
            if (finished) command("seek", "0", "absolute")
            setFlag("pause", false)
        }
    }

    override fun pause() {
        focusResume.forget()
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
        focusResume.forget()
        abandonAudioFocus()
    }

    override fun seekTo(ms: Long) {
        val clamped = clampSeekTarget(ms, _durationMs.value)
        if (clamped == _currentMs.value && _positionReported.value) return
        _currentMs.value = clamped
        call { commandAsync(replies.incrementAndGet(), "seek", (clamped / 1000.0).toString(), "absolute") }
    }

    override fun skip(deltaMs: Long) = seekTo(clampSeekTarget(_currentMs.value + deltaMs, _durationMs.value))

    override fun setVolume(volume: Float) {
        _volume.value = volume.coerceIn(0f, maxVolume)
        applyVolume()
    }

    override fun setMuted(muted: Boolean) {
        _isMuted.value = muted
        applyVolume()
        if (!muted) requestAudioFocus()
    }

    override fun setNormalizationGain(gain: Float) {
        normalization = gain
        applyVolume()
    }

    override fun volumeUp(step: Float) = setVolume(_volume.value + step)
    override fun volumeDown(step: Float) = setVolume(_volume.value - step)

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

    override fun setPreloading(preloading: Boolean) {
        val was = isPreloading.value
        isPreloading.value = preloading
        if (preloading) {
            if (loadedSource != null) call { setFlag("pause", true) }
            applyVolume()
        } else if (was) {
            applyVolume()
            if (!_isMuted.value) requestAudioFocus()
        }
    }

    override suspend fun takeScreenshot(path: String) {}

    override fun release() {
        if (released) return
        released = true
        scope.cancel()
        audioManager.unregisterAudioDeviceCallback(sinkWatcher)
        abandonAudioFocus()
        closing = true
        onMpv { wakeup() }
    }

    // --- Surface ---

    private var surface: SurfaceHolder? = null

    override fun onSurfaceCreated(holder: SurfaceHolder) {
        surface = holder
        call {
            setSurface(holder.surface)
            setString("force-window", "yes")
            setString("vo", "gpu-next")
        }
        _videoOutputReady.value = true
        if (loadedSource != null && _state.value in setOf(PlayerState.PLAYING, PlayerState.PAUSED, PlayerState.BUFFERING)) {
            awaitingPicture = true
            givePictureUpLater()
        }
    }

    override fun onSurfaceSize(width: Int, height: Int) = call { setString("android-surface-size", "${width}x$height") }

    override fun onSurfaceDestroyed(holder: SurfaceHolder) {
        if (surface !== holder) return
        surface = null
        _videoOutputReady.value = config.audioOnly
        if (released) return
        val detached = runCatching {
            calls.submit {
                if (!closed) {
                    mpv.setString("vo", "null")
                    mpv.setString("force-window", "no")
                    mpv.setSurface(null)
                }
            }
        }.getOrNull()
        runCatching { detached?.get(SurfaceReleaseWaitMs, TimeUnit.MILLISECONDS) }
    }

    private fun givePictureUpLater() {
        pictureTimeout?.cancel()
        pictureTimeout = scope.launch {
            delay(PictureReturnTimeoutMs)
            markPictureReturned()
        }
    }

    private fun markPictureReturned() {
        awaitingPicture = false
        pictureTimeout?.cancel()
        _pictureReturns.value++
    }

    // --- Audio ---

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var hasAudioFocus = false
    private val focusResume = FocusResume()

    private val focusRequest: AudioFocusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(if (config.audioOnly) AudioAttributes.CONTENT_TYPE_SPEECH else AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build(),
            )
            .setOnAudioFocusChangeListener { focusChange ->
                val change = focusChangeOf(focusChange) ?: return@setOnAudioFocusChangeListener
                if (change == FocusChange.Loss) hasAudioFocus = false
                if (change == FocusChange.Gain) hasAudioFocus = true
                // A silent preload holds no audible claim: a call ending must not start it.
                if (isPreloading.value) return@setOnAudioFocusChangeListener
                when (focusResume.onChange(change, _state.value == PlayerState.PLAYING)) {
                    FocusAction.Pause -> call { setFlag("pause", true) }
                    FocusAction.Duck -> {
                        ducked = true
                        applyVolume()
                    }
                    FocusAction.Resume -> {
                        ducked = false
                        applyVolume()
                        resume()
                    }
                    FocusAction.Restore -> {
                        ducked = false
                        applyVolume()
                    }
                    FocusAction.None -> {}
                }
            }
            .build()
    }

    private fun requestAudioFocus() {
        if (!hasAudioFocus) hasAudioFocus = audioManager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        if (hasAudioFocus) {
            audioManager.abandonAudioFocusRequest(focusRequest)
            hasAudioFocus = false
        }
    }

    private fun Mpv.applyAudioOutput() {
        val mask = encodingMask(
            *audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).flatMap { it.encodings.asIterable() }.toIntArray(),
        )
        val output = mpvAudioOutput(audioOutputMode, mask)
        setString("audio-spdif", output.spdif)
        setString("audio-channels", output.channels)
    }

    private val sinkWatcher = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = call { applyAudioOutput() }
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = call { applyAudioOutput() }
    }

    init {
        audioManager.registerAudioDeviceCallback(sinkWatcher, Handler(Looper.getMainLooper()))
    }
}
