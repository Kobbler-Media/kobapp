package dev.kobbler.kobplayer

import kotlin.math.roundToLong

/** Per-file options for mpv's loadfile, in the order they are applied. */
internal fun mpvFileOptions(
    source: MediaSource.Url,
    config: PlayerConfig,
    hwdec: String,
    paused: Boolean,
): List<Pair<String, String>> {
    val headers = source.headers.mapKeys { it.key.lowercase() }
    return buildList {
        add("pause" to if (paused) "yes" else "no")
        add("hwdec" to hwdec)
        add("user-agent" to (headers["user-agent"] ?: config.httpUserAgent))
        headers["referer"]?.let { add("referrer" to it) }
        // The share of the cache a stall waits to refill, as VLC's network-caching is.
        add("cache-pause-wait" to ((source.networkCacheMs ?: config.networkCacheMs) / 1000.0).toString())
        source.startTimeSec?.let { add("start" to it.toString()) }
        if (config.audioOnly) add("vid" to "no")
        if (source.fieldCoded) add("deinterlace" to "yes")
        source.audioLanguage?.let { add("alang" to it) }
        when {
            source.subtitlesOff -> add("sid" to "no")
            source.subtitleOrdinal != null -> add("sid" to (source.subtitleOrdinal + 1).toString())
        }
    }
}

// mpv's %length% quoting, so a value may hold commas and equals signs.
internal fun mpvOptionList(options: List<Pair<String, String>>): String =
    options.joinToString(",") { (key, value) -> "$key=%${value.encodeToByteArray().size}%$value" }

/**
 * Zero-copy MediaCodec unless the source is field-coded: mpv deinterlaces on the CPU, so a
 * decoder known to decode fields copies its pictures back, and any other decodes in software
 * (see [FieldDecodeVerdict] for the decoders that take fields and emit nothing).
 */
internal fun mpvHwdec(hardwareAcceleration: Boolean, fieldCoded: Boolean, verdict: FieldDecodeVerdict): String = when {
    !hardwareAcceleration -> "no"
    !fieldCoded -> "mediacodec"
    verdict == FieldDecodeVerdict.HardwareDecodes -> "mediacodec-copy"
    else -> "no"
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
