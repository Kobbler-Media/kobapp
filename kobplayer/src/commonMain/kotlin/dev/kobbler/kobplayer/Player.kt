package dev.kobbler.kobplayer

import androidx.compose.runtime.Stable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Playback state machine:
 * ```
 * IDLE → LOADING → BUFFERING → PLAYING ⇄ PAUSED → FINISHED
 *                                  ↓           ↓
 *                                ERROR       ERROR
 * ```
 * - LOADING: media URL set, connecting/preparing
 * - BUFFERING: had data, now stalled (network hiccup). Distinct from LOADING.
 * - VLC's internal PLAYING→READY transitions are absorbed — you never see them.
 */
enum class PlayerState {
    IDLE,
    LOADING,
    BUFFERING,
    PLAYING,
    PAUSED,
    FINISHED,
    ERROR,
}

data class TrackInfo(
    val id: String,
    val label: String,
    val language: String? = null,
)

sealed class MediaSource {
    data class Url(
        val url: String,
        /**
         * Only `user-agent` and `referer` are honoured: libVLC 3.x takes no others, and
         * nothing relays them any more. A credential belongs in the URL.
         */
        val headers: Map<String, String> = emptyMap(),
        /**
         * This source is interlace-coded, as DVB-T broadcast H.264 is (MBAFF).
         *
         * A fact about the stream, not an instruction to the player: what to do about it
         * belongs to whichever decoder is about to be handed the stream, and the answer
         * differs by silicon — see [FieldDecodeVerdict].
         */
        val fieldCoded: Boolean = false,
        /**
         * This source is a bare MPEG audio (MP3) stream. Its only seek index is a 100-entry
         * table its encoder estimated, which libVLC's own demuxer trusts and then reports the
         * requested time — seconds away from what is playing, deep into a long file.
         */
        val mpegAudio: Boolean = false,
        /**
         * How deep to buffer before this source starts, in ms. Null takes
         * [PlayerConfig.networkCacheMs].
         *
         * Per-source because the number is about the path to the bytes, not about the
         * player: a file off a server on the same LAN needs a fraction of what a remote
         * one does, and one figure that suits a debrid CDN spends most of a second doing
         * nothing on every start and every seek at home. It is paid again on each seek,
         * which is what makes it the dominant cost of a resume.
         */
        val networkCacheMs: Int? = null,
        /**
         * Track selection applied as the stream opens rather than corrected afterwards.
         *
         * Correcting afterwards means waiting for the initial parse, which is not finished
         * until every decoder and the video output exist — long after the tracks
         * themselves are known.
         */
        val audioLanguage: String? = null,
        val subtitleOrdinal: Int? = null,
        val subtitlesOff: Boolean = false,
        /**
         * Where to start, in seconds, applied by the demuxer as the stream opens.
         *
         * Seeking afterwards means waiting for a duration to seek against, and a duration
         * arrives with the initial parse — which is the single longest step of a resume.
         * It also pays the network cache twice: once filling from the head of the file,
         * then again from the seek target, having thrown the first fill away.
         */
        val startTimeSec: Int? = null,
        /** A channel rather than a title: it has no end, so a stop it was not asked for is a dropout. */
        val live: Boolean = false,
        /** The title's length when the stream itself only lists what has been produced so far. */
        val durationHintMs: Long? = null,
        /**
         * Reopens a transcode at a point it has not produced yet. Only a player that cannot
         * seek there on its own calls it; VLC waits out the segments instead.
         */
        val reopenAt: (suspend (playerMs: Long) -> Reopened?)? = null,
        /** Set when [url] is a whole Blu-ray image: what to play from it. */
        val disc: DiscStart? = null,
    ) : MediaSource()
}

sealed interface DiscStart {
    /** The title holding this playlist (its `.mpls` number), without the disc's menus. */
    data class Title(val playlist: Int) : DiscStart

    /** The disc as a disc player starts it, its own menus included; see [playsDiscMenus]. */
    data object Menus : DiscStart
}

/**
 * A native player call that ran [stuckForMs] without returning, so that what waited on it
 * moved to a fresh player. [stuckIn] is where the call was when given up on. [released] is
 * null when it happens, then whether the stuck player came unstuck and was released.
 */
data class PlayerStall(val stuckForMs: Long, val stuckIn: String, val released: Boolean? = null) {
    fun summary(): String = when (released) {
        null -> "a native player call ran ${stuckForMs}ms without returning; what waited on it moved to a fresh player"
        true -> "the player given up on after ${stuckForMs}ms came unstuck and was released"
        false -> "the player given up on after ${stuckForMs}ms is still stuck, and keeps what it holds"
    }
}

/** A reopened stream, and where on the original source's clock it begins. */
data class Reopened(val url: String, val startMs: Long)

data class PlayerConfig(
    val networkCacheMs: Int = 1500,
    val httpUserAgent: String = "Mozilla/5.0",
    val hardwareAcceleration: Boolean = true,
    /** When true, skip video surface allocation — audio playback only. */
    val audioOnly: Boolean = false,
    /** Debug-level backend logging (libvlc `-vv`). Costs thousands of logcat lines/sec during playback. */
    val verboseLogging: Boolean = false,
    val readAhead: ReadAhead = ReadAhead(),
    /** Where the platform offers more than one, see [playerEngines]. */
    val engine: PlayerEngine = PlayerEngine.Vlc,
)

enum class AspectRatio {
    FIT,
    STRETCH,
    CROP,
}

data class Chapter(
    val name: String?,
    val offsetMs: Long,
    val durationMs: Long,
)

/**
 * Typed native player access. Each platform provides its own subclass.
 *
 * Use the convenience methods to safely access platform-specific players
 * from common code (returns null on the wrong platform):
 * ```
 * player.native.asLibVlc()?.player
 * ```
 *
 * Or use exhaustive `when` for platform-specific branching:
 * ```
 * when (val n = player.native) {
 *     is NativePlayer.LibVlc -> ...
 *     is NativePlayer.HtmlVideo -> ...
 *     is NativePlayer.None -> ...
 * }
 * ```
 */
sealed class NativePlayer {
    /** No native player available (stub platforms). */
    data object None : NativePlayer()

    fun asLibVlc(): LibVlc? = this as? LibVlc
    fun asHtmlVideo(): HtmlVideo? = this as? HtmlVideo
    fun asMpv(): Mpv? = this as? Mpv

    // Platform subclasses defined in platform source sets:
    // desktopMain:  class LibVlc(val player: MemorySegment, val libVLC: MemorySegment) : NativePlayer()
    // androidMain:  class LibVlc(val player: MediaPlayer, val libVLC: LibVLC) : NativePlayer()
    // iosMain:      class LibVlc(val player: CPointer<libvlc_media_player_t>, val libVLC: CPointer<libvlc_instance_t>) : NativePlayer()
    // wasmJsMain:   class HtmlVideo(val element: HTMLVideoElement) : NativePlayer()
    // androidMain:  class Mpv(val player: dev.kobbler.mpv.Mpv) : NativePlayer()

    // Forward declarations so common code can reference them in `when` branches.
    // Properties are typed as Any here — use the platform-specific typed extensions below.
    class LibVlc internal constructor(val player: Any, val libVLC: Any) : NativePlayer()
    class HtmlVideo internal constructor(val element: Any) : NativePlayer()
    class Mpv internal constructor(val player: Any) : NativePlayer()
}

/**
 * KobPlayer — a KMP media player interface.
 *
 * **Tier 1:** Use the properties and methods below for 90% of use cases.
 * Everything is a [StateFlow] — collect with `.collectAsState()` in Compose.
 *
 * **Tier 2:** Access `native` for the raw underlying player when you need
 * platform-specific APIs that aren't on this interface.
 */
@Stable
interface Player {
    // -- Playback state --
    val state: StateFlow<PlayerState>
    val isPlaying: StateFlow<Boolean>
    val currentMs: StateFlow<Long>
    /**
     * True once the decoder has reported a position since the last [load]. Until then
     * [currentMs] is only where the source was asked to open, which a demuxer that
     * ignored the open-time start never went near.
     */
    val positionReported: StateFlow<Boolean>
    /**
     * A picture of the current title has been shown since the last [load]. A player that
     * says it is playing can be seconds from its first frame; on Android, VLC's position
     * reports trail the first picture by as much again.
     */
    val pictureShown: StateFlow<Boolean> get() = positionReported
    val durationMs: StateFlow<Long>
    val error: StateFlow<Throwable?>

    // -- Buffering --
    /** True when the player is waiting for data (LOADING or BUFFERING state). */
    val isBuffering: StateFlow<Boolean>
    /** How full the buffer is, 0.0..1.0. */
    val bufferPercent: StateFlow<Float>

    // -- Audio --
    /** Current volume, 0.0..[maxVolume]. */
    val volume: StateFlow<Float>
    /** Maximum volume. 2.0 on VLC platforms (supports amplification), 1.0 on web. */
    val maxVolume: Float
    val isMuted: StateFlow<Boolean>
    val audioTracks: StateFlow<List<TrackInfo>>
    val selectedAudioTrack: StateFlow<TrackInfo?>

    // -- Subtitles --
    val subtitleTracks: StateFlow<List<TrackInfo>>
    val selectedSubtitleTrack: StateFlow<TrackInfo?>

    // -- Chapters --
    val chapters: StateFlow<List<Chapter>>
    val currentChapter: StateFlow<Chapter?>

    // -- Speed --
    val playbackSpeed: StateFlow<Float>

    // -- Display --
    val aspectRatio: StateFlow<AspectRatio>
    /** Display dimensions (width, height), sample aspect applied. (0,0) until video track is decoded. */
    val videoSize: StateFlow<Pair<Int, Int>>

    // -- Commands --
    fun load(source: MediaSource)
    fun play()
    fun pause()
    /** Stop playback and unload media. Player can be reused via load(). */
    fun stop() { pause() }
    fun togglePlayPause()
    fun seekTo(ms: Long)
    /** Relative seek: skip(5000) = forward 5s, skip(-10000) = back 10s. */
    fun skip(deltaMs: Long)
    fun setVolume(volume: Float)
    fun setMuted(muted: Boolean)
    /** Multiplies [volume] on its way out, to level a title's loudness; see [loudnessGain]. */
    fun setNormalizationGain(gain: Float)
    fun volumeUp(step: Float = 0.1f)
    fun volumeDown(step: Float = 0.1f)
    fun setPlaybackSpeed(speed: Float)
    fun selectAudioTrack(track: TrackInfo?)
    fun selectSubtitleTrack(track: TrackInfo?)
    /** Shows subtitles [ms] later than they are written, or earlier when negative. */
    fun setSubtitleDelay(ms: Long) {}
    fun setAspectRatio(ratio: AspectRatio)
    fun setAudioOutputMode(mode: AudioOutputMode) {}
    /** Applies from the next [load]; see [videoDecoderChoices]. */
    fun setVideoDecoding(decoding: VideoDecoding) {}
    fun setMatchDisplayRefresh(enabled: Boolean) {}
    fun setPictureCrop(crop: PictureCrop?) {}
    /** Hint that the player is silently preloading — platforms that render to a
     *  surface (Android) can defer video output until preloading ends to avoid
     *  showing corrupt frames before the first keyframe. No-op on other platforms. */
    fun setPreloading(preloading: Boolean) {}
    fun setChapter(chapter: Chapter)
    /** Whether a disc started with [DiscStart.Menus] has a menu of its own on screen. */
    val discMenu: StateFlow<DiscMenu> get() = NoDiscMenu
    /** Whether [DiscKey.TopMenu] would be answered: the disc has a top menu and allows it where it is. */
    val discTopMenu: StateFlow<Boolean> get() = Never
    /** The disc paused its film itself, from a menu of its own that lets it go on. */
    val discPaused: StateFlow<Boolean> get() = Never
    fun sendDiscKey(key: DiscKey) {}
    /** The mouse over a disc's menu, in fractions of the whole picture; see [pointDiscAt]. */
    fun pointDisc(x: Float, y: Float, press: Boolean) {}
    /** Save current frame to file. */
    suspend fun takeScreenshot(path: String)
    /**
     * Build the video output now rather than at [play], without ending a silent preload.
     *
     * The decoder and the video output are only created once a surface is attached, and a
     * preload detaches it to stay invisible — so on every start the hardware decoder was
     * being spun up at the one moment the viewer is watching for a picture. Call this
     * once the preload has seeked, so what the surface can show is the right frame.
     */
    fun warmVideoOutput() {}

    /**
     * True once there is a surface for decoded video to go to.
     *
     * A hardware decoder is chosen when the elementary stream is opened, and on Android it
     * can only be chosen if there is a window to hand it: open the media with no surface
     * attached and VLC falls through to the software decoder and stays there for the whole
     * of that playback. So a load waits for this. Platforms that hand the decoder a surface
     * of their own are ready by definition.
     */
    val videoOutputReady: StateFlow<Boolean> get() = AlwaysReady

    /** Each native call given up on, see [PlayerStall]. */
    val stalls: Flow<PlayerStall> get() = emptyFlow()

    /** Each [PlaybackGlitch] seen while playback carried on. */
    val glitches: Flow<PlaybackGlitch> get() = emptyFlow()

    /** Release all resources. Called automatically by [rememberPlayer] on dispose. */
    fun release()

    // -- Tier 2: typed native access --
    val native: NativePlayer
}

/**
 * A seek target held against [durationMs], where a non-positive duration means the
 * demuxer has not reported one yet.
 *
 * Clamping to an unknown duration pins every target to zero, which is how a resume seek
 * issued during a slow parse turned into "start from the beginning".
 */
fun clampSeekTarget(ms: Long, durationMs: Long): Long =
    if (durationMs > 0) ms.coerceIn(0, durationMs) else ms.coerceAtLeast(0)

/**
 * The state a player is in once its media clock has moved again.
 *
 * VLC closes a buffering cycle with a full-cache event when a stream opens, but after a
 * seek it does not always raise one — and a full-cache event was the only way out of
 * [PlayerState.BUFFERING]. The transport then spun for the rest of the title while the
 * audio played on underneath. A clock that advances is the proof the stall ended, and it
 * is the one signal the seek and the open path share.
 *
 * [preloading] holds a muted preload where it is: it auto-starts and is paused again
 * from the playing event, and the clock it ticks in between is not the viewer's playback.
 */
/** What a play/pause tap should do to a player in a given state. */
enum class PlayPauseIntent { Play, Pause, None }

enum class SurfaceReturnRedraw { Now, Deferred, NextPicture, None }

// A surface handed back mid-title gets a decoder that has lost its reference frames;
// without a seek the screen stays black until the stream's next keyframe. A paused title
// waits for its video track to be reselected first, or for play, whichever comes first.
// A title being opened again (the app back to a player that went idle meanwhile) has
// nothing to redraw, so the last frame stands in until the open's first picture.
fun surfaceReturnRedraw(current: PlayerState): SurfaceReturnRedraw = when (current) {
    PlayerState.PLAYING, PlayerState.BUFFERING -> SurfaceReturnRedraw.Now
    PlayerState.PAUSED -> SurfaceReturnRedraw.Deferred
    PlayerState.IDLE, PlayerState.LOADING -> SurfaceReturnRedraw.NextPicture
    PlayerState.FINISHED, PlayerState.ERROR -> SurfaceReturnRedraw.None
}

/**
 * A transport tap read against the state the player is in.
 *
 * The tap used to be honoured only in [PlayerState.PLAYING] and [PlayerState.PAUSED], so
 * for the length of every buffering spell the button did nothing at all. A stall is a
 * state playback passes through, not one it sits in: [PlayerState.BUFFERING] is only ever
 * entered from playback, and [PlayerState.LOADING] is a start already under way — either
 * way sound is coming or already here, and the tap means stop.
 */
fun playPauseIntent(current: PlayerState): PlayPauseIntent =
    when (current) {
        PlayerState.PAUSED -> PlayPauseIntent.Play
        PlayerState.PLAYING, PlayerState.BUFFERING, PlayerState.LOADING -> PlayPauseIntent.Pause
        PlayerState.IDLE, PlayerState.FINISHED, PlayerState.ERROR -> PlayPauseIntent.None
    }

/** Whether a request for [playing] from outside the transport needs a tap of it to get there. */
fun tapReaches(playing: Boolean, current: PlayerState): Boolean =
    when (playPauseIntent(current)) {
        PlayPauseIntent.Pause -> !playing
        PlayPauseIntent.Play -> playing
        PlayPauseIntent.None -> false
    }

// More than credits rounding or a last partial segment, less than anything a viewer would
// call the end; a short title gets a tenth of its length instead. Never under the floor:
// the last position report trails the real end by a few hundred milliseconds.
private const val END_SLACK_MS = 10_000L
private const val END_SLACK_FRACTION = 10
private const val END_SLACK_FLOOR_MS = 1_500L

private fun endSlackMs(durationMs: Long): Long =
    minOf(END_SLACK_MS, durationMs / END_SLACK_FRACTION).coerceAtLeast(END_SLACK_FLOOR_MS)

/**
 * libVLC 4 reports a stop, not an end: the same event follows our own stop, every media
 * swap, and a stream that dropped out — a server restarting, a connection lost. Only one
 * nobody asked for, at the end of what the title said its length was, means it ran out;
 * short of that it is an error, so the app reconnects rather than moving on.
 */
fun stateOnStopping(
    current: PlayerState,
    requested: Boolean,
    positionMs: Long,
    durationMs: Long,
    live: Boolean = false,
): PlayerState = when {
    requested || current == PlayerState.IDLE || current == PlayerState.ERROR -> current
    live -> PlayerState.ERROR
    durationMs > 0 && durationMs - positionMs > endSlackMs(durationMs) -> PlayerState.ERROR
    else -> PlayerState.FINISHED
}

class StreamStoppedShort(positionMs: Long, durationMs: Long, live: Boolean) :
    Exception(
        if (live) "Live stream stopped after ${positionMs / 1000}s"
        else "Stream stopped at ${positionMs / 1000}s of ${durationMs / 1000}s",
    )

/**
 * Buffering interrupts playback; it never starts it. A paused player re-filling after a
 * seek stays paused, or the next play press reads it as playing and pauses instead.
 */
fun stateOnBuffering(current: PlayerState, full: Boolean): PlayerState = when {
    !full && current == PlayerState.PLAYING -> PlayerState.BUFFERING
    full && current == PlayerState.BUFFERING -> PlayerState.PLAYING
    else -> current
}

fun stateAfterClockAdvance(current: PlayerState, preloading: Boolean = false): PlayerState =
    when {
        preloading -> current
        current == PlayerState.LOADING || current == PlayerState.BUFFERING -> PlayerState.PLAYING
        else -> current
    }

private val AlwaysReady: StateFlow<Boolean> = MutableStateFlow(true)
private val NoDiscMenu: StateFlow<DiscMenu> = MutableStateFlow(DiscMenu.None)
private val Never: StateFlow<Boolean> = MutableStateFlow(false)

// Android's libVLC reports the clock with every picture; each report recomposes whatever
// shows the position. A step this size still moves a seconds readout on time.
private const val PositionPublishStepMs = 200L

fun publishedPosition(published: Long, reported: Long): Long = published(published, reported, PositionPublishStepMs)

// A live stream's length grows with every packet, and each change recomposes what shows it.
private const val LengthPublishStepMs = 1_000L

fun publishedLength(published: Long, reported: Long): Long = published(published, reported, LengthPublishStepMs)

private fun published(published: Long, reported: Long, stepMs: Long): Long =
    if (reported < published || reported - published >= stepMs) reported else published
