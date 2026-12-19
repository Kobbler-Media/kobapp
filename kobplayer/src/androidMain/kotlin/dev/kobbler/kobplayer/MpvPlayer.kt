package dev.kobbler.kobplayer

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import dev.kobbler.mpv.Mpv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.coroutines.CoroutineContext

// A paused title that cannot seek never redraws; the held frame must still go eventually.
private const val PictureReturnTimeoutMs = 3_000L

// The surface is destroyed as soon as surfaceDestroyed returns, so mpv is let go of it first.
private const val SurfaceReleaseWaitMs = 2_000L
private const val FreshSurfaceWaitMs = 2_000L

private fun PlayerConfig.forDevice(context: Context) =
    if (context.getSystemService(ActivityManager::class.java).isLowRamDevice) copy(readAhead = readAhead.forLowRam()) else this

private fun androidOptions(context: Context): List<Pair<String, String>> {
    return listOf(
        // Until a surface arrives; an Android vo opened without one takes the video track down with it.
        "vo" to "null",
        "gpu-context" to "android",
        "opengl-es" to "yes",
        "hwdec-codecs" to "all",
        "ao" to "audiotrack",
        "sub-font" to "Roboto",
        "tls-verify" to "yes",
        "tls-ca-file" to mpvCaFile(context).path,
    ) + listOfNotNull(
        // A TV box's GPU can't run gpu-next's default scaling, dithering and LUTs at 1080p60
        // (the Chromecast HD presented 25 frames a second), and its pictures arrive at the
        // screen's size anyway. Phones keep the quality path.
        ("profile" to "fast").takeIf { context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) },
    )
}

private class SubtitleSurface(val surface: Surface, val width: Int, val height: Int)

/** mpv through kobmpv's libmpv, drawing into the app's own surfaces. */
internal class MpvPlayer(
    private val context: Context,
    parentContext: CoroutineContext,
    config: PlayerConfig,
) : MpvPlayerBase(
    parentContext,
    config.forDevice(context),
    androidOptions(context),
    { Executors.newSingleThreadExecutor { Thread(it, "kobplayer-mpv").apply { isDaemon = true } }.asCoroutineDispatcher() },
    { name, body -> thread(name = name, isDaemon = true) { body() } },
), SurfacePlayer {

    init {
        Mpv.installDiscIo(mpvCaFile(context).path)
    }

    private val MpvClient.mpv get() = (this as AndroidMpvClient).mpv

    override fun newClient() = AndroidMpvClient(Mpv(context))

    override val native: NativePlayer get() = NativePlayer.Mpv(client.mpv)

    override val decodedPicture: StateFlow<DecodedPicture?> = MutableStateFlow(null)
    private val surfaces = SurfaceSlot<SurfaceHolder>()
    override val surfaceEpoch: StateFlow<Int> = surfaces.epoch
    override var subtitlesView: SurfaceView? = null
        set(value) {
            field?.holder?.removeCallback(subtitleSurface)
            field = value
            value?.holder?.addCallback(subtitleSurface)
        }

    // Not through the call lane: a surface must be let go of before surfaceDestroyed returns, and
    // mpv takes this from any thread without waiting on its own.
    private val subtitleSurface = object : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) = Unit
        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            subtitles = SubtitleSurface(holder.surface, width, height)
            runCatching { client.mpv.show(subtitles) }
        }
        override fun surfaceDestroyed(holder: SurfaceHolder) {
            subtitles = null
            runCatching { client.mpv.show(null) }
        }
    }
    @Volatile private var subtitles: SubtitleSurface? = null

    private fun Mpv.show(subtitles: SubtitleSurface?) =
        setSubtitleSurface(subtitles?.surface, subtitles?.width ?: 0, subtitles?.height ?: 0)
    private val _videoOutputReady = MutableStateFlow(config.audioOnly)
    override val videoOutputReady: StateFlow<Boolean> = _videoOutputReady.asStateFlow()
    private val _pictureReturns = MutableStateFlow(0)
    override val pictureReturns: StateFlow<Int> = _pictureReturns.asStateFlow()
    @Volatile private var awaitingPicture = false
    private var pictureTimeout: Job? = null

    init {
        if (!config.audioOnly) DeviceFieldDecode.selfTestIfUnknown(context)
    }

    override fun hwdecFor(source: MediaSource.Url) =
        mpvHwdec(config.hardwareAcceleration, source.fieldCoded, DeviceFieldDecode.verdict(context))

    // `adb shell setprop log.tag.kobplayer DEBUG` (or VERBOSE, for mpv's debug level), then a fresh player.
    override fun nativeLogLevel() = when {
        Log.isLoggable("kobplayer", Log.VERBOSE) -> "debug"
        Log.isLoggable("kobplayer", Log.DEBUG) -> "v"
        else -> null
    }

    override fun onLog(level: Int, prefix: String?, text: String) {
        val line = "[$prefix] $text"
        when {
            level <= MpvLogLevel.ERROR -> Log.e("kobplayer", line)
            level <= MpvLogLevel.WARN -> Log.w("kobplayer", line)
            level <= MpvLogLevel.INFO -> Log.i("kobplayer", line)
            else -> Log.d("kobplayer", line)
        }
    }

    override fun beforeOpen(source: MediaSource.Url) {
        awaitingPicture = true
        givePictureUpLater()
    }

    override fun onPicture() {
        if (awaitingPicture) markPictureReturned()
    }

    override fun play() {
        focusResume.forget()
        super.play()
    }

    override fun pause() {
        focusResume.forget()
        super.pause()
    }

    override fun stop() {
        focusResume.forget()
        super<MpvPlayerBase>.stop()
    }

    override fun onRelease() {
        subtitlesView = null
        runCatching { client.mpv.show(null) }
        audioManager.unregisterAudioDeviceCallback(sinkWatcher)
        context.unregisterReceiver(wakeWatcher)
    }

    // --- Surface ---

    @Volatile private var hwdec = if (config.hardwareAcceleration) "mediacodec" else "no"
    @Volatile private var vo = "null"

    override fun MpvClient.prepareVideoOutput(hwdec: String) {
        this@MpvPlayer.hwdec = hwdec
        applyVideoOutput()
    }

    private fun MpvClient.applyVideoOutput() {
        if (surfaces.current == null) return
        val wanted = mpvAndroidVo(hwdec)
        if (wanted == vo) return
        setString("vo", wanted)
        vo = wanted
    }

    @Volatile private var attached: SurfaceHolder? = null

    private fun MpvClient.attach(holder: SurfaceHolder) {
        attached = holder
        mpv.setSurface(holder.surface)
        mpv.show(subtitles)
        setString("force-window", "yes")
        applyVideoOutput()
    }

    // The stuck player's decoder holds the surface, and nothing but the surface's end takes it
    // back, so the fresh one gets a new one.
    override suspend fun adoptFreshClient(stuck: MpvClient, fresh: MpvClient) {
        vo = "null"
        val holder = withContext(Dispatchers.Main) { surfaces.renew(FreshSurfaceWaitMs) } ?: return
        runCatching { fresh.attach(holder) }
    }

    override fun onSurfaceCreated(holder: SurfaceHolder) {
        surfaces.created(holder)
        call { if (surfaces.current === holder && attached !== holder) attach(holder) }
        _videoOutputReady.value = true
        if (loadedSource != null && state.value in setOf(PlayerState.PLAYING, PlayerState.PAUSED, PlayerState.BUFFERING)) {
            awaitingPicture = true
            givePictureUpLater()
        }
    }

    override fun onSurfaceSize(width: Int, height: Int) = call { setString("android-surface-size", "${width}x$height") }

    override fun onSurfaceDestroyed(holder: SurfaceHolder) {
        if (!surfaces.destroyed(holder)) return
        attached = null
        _videoOutputReady.value = config.audioOnly
        if (released) return
        runBlocking {
            withTimeoutOrNull(SurfaceReleaseWaitMs) {
                await {
                    setString("vo", "null")
                    vo = "null"
                    setString("force-window", "no")
                    mpv.setSurface(null)
                }
            }
        }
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
                when (focusResume.onChange(change, state.value == PlayerState.PLAYING)) {
                    FocusAction.Pause -> super.pause()
                    FocusAction.Duck -> duck(true)
                    FocusAction.Resume -> {
                        duck(false)
                        resume()
                    }
                    FocusAction.Restore -> duck(false)
                    FocusAction.None -> {}
                }
            }
            .build()
    }

    override fun claimAudio() {
        if (!hasAudioFocus) hasAudioFocus = audioManager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    override fun releaseAudio() {
        if (hasAudioFocus) {
            audioManager.abandonAudioFocusRequest(focusRequest)
            hasAudioFocus = false
        }
    }

    override fun passthroughMask(): Long = encodingMask(
        *audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).flatMap { it.encodings.asIterable() }.toIntArray(),
    )

    private val sinkWatcher = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = call { applyAudioOutput() }
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = call { applyAudioOutput() }
    }

    // A TV box that sleeps with the TV can come back with its AudioTrack dead and no sink ever
    // reported gone. Playing, the sound evidently survived, and a rebuild would be heard.
    private val wakeWatcher = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (state.value != PlayerState.PLAYING) call { command("ao-reload") }
        }
    }

    init {
        audioManager.registerAudioDeviceCallback(sinkWatcher, Handler(Looper.getMainLooper()))
        context.registerReceiver(wakeWatcher, IntentFilter(Intent.ACTION_SCREEN_ON))
        start()
    }
}
