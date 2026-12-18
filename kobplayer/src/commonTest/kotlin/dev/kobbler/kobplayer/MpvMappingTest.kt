package dev.kobbler.kobplayer

import kotlin.test.Test
import kotlin.test.assertEquals

class MpvMappingTest {

    private fun options(source: MediaSource.Url, config: PlayerConfig = PlayerConfig()) =
        mpvFileOptions(source, config, hwdec = "mediacodec").toMap()

    @Test
    fun aTitleOpensWhereAndHowItWasAskedFor() {
        data class Case(val name: String, val source: MediaSource.Url, val config: PlayerConfig, val expected: Map<String, String?>)
        val url = "https://x/y.mkv"
        listOf(
            Case("defaults", MediaSource.Url(url), PlayerConfig(),
                mapOf("pause" to null, "hwdec" to "mediacodec", "user-agent" to "Mozilla/5.0", "cache-pause-wait" to "1.5",
                    "start" to null, "vid" to null, "sid" to null, "deinterlace" to null, "cache-pause-initial" to "yes")),
            Case("resume", MediaSource.Url(url, startTimeSec = 754), PlayerConfig(), mapOf("start" to "754")),
            Case("headers win over the config", MediaSource.Url(url, headers = mapOf("User-Agent" to "kob", "Referer" to "https://r/")),
                PlayerConfig(), mapOf("user-agent" to "kob", "referrer" to "https://r/")),
            Case("cache per source", MediaSource.Url(url, networkCacheMs = 300), PlayerConfig(), mapOf("cache-pause-wait" to "0.3")),
            Case("audio language", MediaSource.Url(url, audioLanguage = "jpn"), PlayerConfig(), mapOf("alang" to "jpn")),
            Case("subtitles off", MediaSource.Url(url, subtitlesOff = true, subtitleOrdinal = 2), PlayerConfig(), mapOf("sid" to "no")),
            Case("subtitle ordinal is 0-based, mpv ids 1-based", MediaSource.Url(url, subtitleOrdinal = 0), PlayerConfig(), mapOf("sid" to "1")),
            Case("audio only", MediaSource.Url(url), PlayerConfig(audioOnly = true), mapOf("vid" to "no")),
        ).forEach { case ->
            val got = options(case.source, case.config)
            case.expected.forEach { (key, value) -> assertEquals(value, got[key], "${case.name}: $key in $got") }
        }
    }

    @Test
    fun aDiscImageOpensThroughLibblurayAtItsPlaylist() {
        assertEquals("https://x/y.mkv", mpvTarget(MediaSource.Url("https://x/y.mkv")))
        assertEquals("bd://mpls/800/https://x/disc.iso?t=1#playlist=800", mpvTarget(MediaSource.Url("https://x/disc.iso?t=1", discPlaylist = 800)))
    }

    @Test
    fun androidPicturesGoStraightToTheScreenUnlessMpvMustDrawOnThem() {
        data class Case(val hwdec: String, val subtitleCodec: String?, val expected: String)
        listOf(
            Case("mediacodec", null, "mediacodec_embed"),
            Case("mediacodec", "subrip", "mediacodec_embed"),
            Case("mediacodec", "ass", "mediacodec_embed"),
            Case("mediacodec", "hdmv_pgs_subtitle", "gpu-next"),
            Case("mediacodec", "dvb_subtitle", "gpu-next"),
            Case("mediacodec", "dvd_subtitle", "gpu-next"),
            Case("no", null, "gpu-next"),
        ).forEach { assertEquals(it.expected, mpvAndroidVo(it.hwdec, it.subtitleCodec), it.toString()) }
    }

    @Test
    fun mpvDeinterlacesOnlyPicturesItCanReach() {
        val fieldCoded = MediaSource.Url("https://x/y.ts", fieldCoded = true)
        listOf("mediacodec" to null, "no" to "yes", "videotoolbox-copy" to "yes", "auto-safe" to "yes").forEach { (hwdec, expected) ->
            assertEquals(expected, mpvFileOptions(fieldCoded, PlayerConfig(), hwdec).toMap()["deinterlace"], hwdec)
        }
        assertEquals(null, mpvFileOptions(MediaSource.Url("https://x/y.ts"), PlayerConfig(), "no").toMap()["deinterlace"])
    }

    @Test
    fun optionValuesAreQuotedByLength() {
        assertEquals(
            "user-agent=%8%a, b=c,d,start=%2%10",
            mpvOptionList(listOf("user-agent" to "a, b=c,d", "start" to "10")),
        )
    }

    @Test
    fun hardwareDecodingFollowsTheFieldDecodeVerdict() {
        data class Case(val hw: Boolean, val fieldCoded: Boolean, val verdict: FieldDecodeVerdict, val expected: String)
        listOf(
            Case(false, false, FieldDecodeVerdict.HardwareDecodes, "no"),
            Case(true, false, FieldDecodeVerdict.Unknown, "mediacodec"),
            Case(true, false, FieldDecodeVerdict.HardwareEmitsNothing, "mediacodec"),
            // As VLC does: a decoder known to decode fields keeps them, deinterlacing as it outputs.
            Case(true, true, FieldDecodeVerdict.HardwareDecodes, "mediacodec"),
            Case(true, true, FieldDecodeVerdict.Unknown, "no"),
            Case(true, true, FieldDecodeVerdict.HardwareEmitsNothing, "no"),
        ).forEach { (hw, fieldCoded, verdict, expected) ->
            assertEquals(expected, mpvHwdec(hw, fieldCoded, verdict), "hw=$hw fieldCoded=$fieldCoded $verdict")
        }
    }

    @Test
    fun videoToolboxCopiesFieldCodedPicturesBackForTheCpuDeinterlacer() {
        listOf(
            Triple(false, false, "no"),
            Triple(false, true, "no"),
            Triple(true, false, "videotoolbox"),
            Triple(true, true, "videotoolbox-copy"),
        ).forEach { (hw, fieldCoded, expected) ->
            assertEquals(expected, mpvVideoToolboxHwdec(hw, fieldCoded), "hw=$hw fieldCoded=$fieldCoded")
        }
    }

    @Test
    fun audioOutputModesBecomeSpdifCodecsAndChannels() {
        val dolby = encodingMask(ENCODING_AC3, ENCODING_E_AC3)
        val everything = encodingMask(*PASSTHROUGH_ENCODINGS.toIntArray())
        listOf(
            Triple(AudioOutputMode.AUTO, dolby, MpvAudioOutput("ac3,eac3", "stereo")),
            Triple(AudioOutputMode.AUTO, 0L, MpvAudioOutput("", "stereo")),
            Triple(AudioOutputMode.STEREO, dolby, MpvAudioOutput("", "stereo")),
            Triple(AudioOutputMode.SURROUND, dolby, MpvAudioOutput("", "auto")),
            Triple(AudioOutputMode.PASSTHROUGH, everything, MpvAudioOutput("ac3,eac3,dts,dts-hd,truehd", "auto")),
            Triple(AudioOutputMode.PASSTHROUGH, 0L, MpvAudioOutput("", "auto")),
        ).forEach { (mode, mask, expected) -> assertEquals(expected, mpvAudioOutput(mode, mask), "$mode $mask") }
    }

    @Test
    fun chaptersRunToTheNextOneOrTheEnd() {
        assertEquals(
            listOf(Chapter("Intro", 0, 90_000), Chapter(null, 90_000, 1_410_000)),
            mpvChapters(listOf("Intro" to 0.0, null to 90.0), durationMs = 1_500_000),
        )
    }

    @Test
    fun engineKeysRoundTrip() {
        PlayerEngine.entries.forEach { assertEquals(it, PlayerEngine.fromKey(it.key)) }
        assertEquals(PlayerEngine.Vlc, PlayerEngine.fromKey(null))
        assertEquals(PlayerEngine.Vlc, PlayerEngine.fromKey("gstreamer"))
    }
}
