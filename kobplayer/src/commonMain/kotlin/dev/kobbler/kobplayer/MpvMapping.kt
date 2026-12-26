package dev.kobbler.kobplayer

import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Per-file options for mpv's loadfile, in the order they are applied. */
internal fun mpvFileOptions(
    source: MediaSource.Url,
    config: PlayerConfig,
    hwdec: String,
): List<Pair<String, String>> {
    val headers = source.headers.mapKeys { it.key.lowercase() }
    val runsMenus = source.disc == DiscStart.Menus
    return buildList {
        add("hwdec" to hwdec)
        add("user-agent" to (headers["user-agent"] ?: config.httpUserAgent))
        headers["referer"]?.let { add("referrer" to it) }
        if (runsMenus) {
            addAll(discMenuOptions)
        } else {
            // VLC's network-caching: buffered before every start and seek, and refilled after a
            // stall. mpv alone would start on the first frame and stall at once; on a channel, it
            // would play at the live edge, where every hiccup of the tuner starves the audio.
            add("cache-pause-wait" to ((source.networkCacheMs ?: config.networkCacheMs) / 1000.0).toString())
            add("cache-pause-initial" to "yes")
        }
        // FFmpeg otherwise gives a broadcast 7 s for every stream in it to say what it is, and data streams never do.
        if (source.live) add("demuxer-lavf-analyzeduration" to "2")
        source.startTimeSec?.takeUnless { runsMenus }?.let { add("start" to it.toString()) }
        if (config.audioOnly) add("vid" to "no")
        // MediaCodec's zero-copy pictures never reach mpv's filters; the decoder deinterlaces those.
        if (source.fieldCoded && hwdec != "mediacodec") add("deinterlace" to "yes")
        source.audioLanguage?.let { add("alang" to it) }
        when {
            runsMenus -> {}
            source.subtitlesOff -> add("sid" to "no")
            source.subtitleOrdinal != null -> add("sid" to (source.subtitleOrdinal + 1).toString())
        }
    }
}

/** [part] of a [width]×[height] picture as mpv's video-crop; empty for all of it. */
internal fun mpvVideoCrop(part: PictureCrop, width: Int, height: Int): String {
    if (part == WholePicture || width <= 0 || height <= 0) return ""
    fun at(fraction: Double, size: Int) = (fraction * size).roundToInt()
    return "${at(part.width, width)}x${at(part.height, height)}+${at(part.x, width)}+${at(part.y, height)}"
}

// As VLC: MediaCodec's pictures go straight to the screen, where the device can switch the
// display's rate and HDR mode for them; mpv's GPU output shows what the CPU decodes.
internal fun mpvAndroidVo(hwdec: String): String = if (hwdec == "mediacodec") MpvEmbedVo else "gpu-next"

internal const val MpvEmbedVo = "mediacodec_embed"

internal fun mpvTarget(source: MediaSource.Url): String = when (val disc = source.disc) {
    null -> source.url
    is DiscStart.Title -> "bd://mpls/${disc.playlist}/${source.url}"
    DiscStart.Menus -> "bd://menu/${source.url}"
}

// mpv reads a disc with menus only as it plays it, so no cache ever fills, the sound needs more in hand than usual, and
// one clip follows another without a new load. Each is opened by its first picture: FFmpeg would search a quiet
// background to its end for what the menu in it is coded with, and the menu with it is over by then. The disc says
// which subtitles show.
private val discMenuOptions = listOf(
    "keep-open" to "no",
    "cache-pause" to "no",
    "audio-buffer" to "1",
    "demuxer-lavf-analyzeduration" to "0.1",
    "demuxer-lavf-o" to "max_probe_packets=1",
)

/** What discnav calls [key]. */
internal fun mpvDiscAction(key: DiscKey): String = when (key) {
    DiscKey.Up -> "up"
    DiscKey.Down -> "down"
    DiscKey.Left -> "left"
    DiscKey.Right -> "right"
    DiscKey.Select -> "select"
    DiscKey.PopupMenu -> "popup"
    DiscKey.TopMenu -> "menu"
}

// mpv's %length% quoting, so a value may hold commas and equals signs.
internal fun mpvOptionList(options: List<Pair<String, String>>): String =
    options.joinToString(",") { (key, value) -> "$key=%${value.encodeToByteArray().size}%$value" }

/**
 * Zero-copy MediaCodec, as VLC decodes: a field-coded source stays on a decoder known to decode
 * fields, which deinterlaces as it outputs (a copy back for mpv's CPU deinterlacer is far too slow
 * on a TV box). Any other decoder may take fields and emit nothing ([FieldDecodeVerdict]), so
 * mpv decodes and deinterlaces those in software.
 */
internal fun mpvHwdec(hardwareAcceleration: Boolean, fieldCoded: Boolean, verdict: FieldDecodeVerdict): String = when {
    !hardwareAcceleration -> "no"
    !fieldCoded || verdict == FieldDecodeVerdict.HardwareDecodes -> "mediacodec"
    else -> "no"
}

/** Zero-copy VideoToolbox, copied back to memory for mpv's CPU deinterlacer when the source is field-coded. */
internal fun mpvVideoToolboxHwdec(hardwareAcceleration: Boolean, fieldCoded: Boolean): String = when {
    !hardwareAcceleration -> "no"
    fieldCoded -> "videotoolbox-copy"
    else -> "videotoolbox"
}

internal data class MpvAudioOutput(val spdif: String, val channels: String)

private val spdifCodecs = listOf(
    ENCODING_AC3 to "ac3",
    ENCODING_E_AC3 to "eac3",
    ENCODING_DTS to "dts",
    ENCODING_DTS_HD to "dts-hd",
    ENCODING_DOLBY_TRUEHD to "truehd",
)

/** What [audioOutputDevice] picks for libVLC, as mpv's audio-spdif and audio-channels. */
internal fun mpvAudioOutput(mode: AudioOutputMode, passthroughMask: Long): MpvAudioOutput {
    val bitstream = spdifCodecs.filter { (encoding, _) -> passthroughMask and (1L shl encoding) != 0L }
        .joinToString(",") { it.second }
    return when (mode) {
        AudioOutputMode.AUTO -> MpvAudioOutput(bitstream, "stereo")
        AudioOutputMode.STEREO -> MpvAudioOutput("", "stereo")
        AudioOutputMode.SURROUND -> MpvAudioOutput("", "auto")
        AudioOutputMode.PASSTHROUGH -> MpvAudioOutput(bitstream, "auto")
    }
}

internal fun mpvChapters(starts: List<Pair<String?, Double>>, durationMs: Long): List<Chapter> =
    starts.mapIndexed { i, (title, startSec) ->
        val offsetMs = (startSec * 1000).roundToLong()
        val endMs = starts.getOrNull(i + 1)?.let { (it.second * 1000).roundToLong() } ?: durationMs
        Chapter(title, offsetMs, (endMs - offsetMs).coerceAtLeast(0))
    }
