package dev.kobbler.app.ui.player

import dev.kobbler.app.data.AudioTrackDto
import dev.kobbler.app.data.PlaybackSubtitleTrackDto
import dev.kobbler.kobplayer.TrackInfo
import kotlin.test.Test
import kotlin.test.assertEquals

class TrackLabelsTest {

    private val release = "Some.Film.2005.720p.BluRay.DTS.x264-GROUP"

    @Test
    fun `untagged audio tracks go by what they are, and then by number`() {
        val tracks = listOf(
            AudioTrackDto(streamIndex = 1, codec = "dts", channels = 6), AudioTrackDto(streamIndex = 2, codec = "dts", channels = 6),
            AudioTrackDto(streamIndex = 3, codec = "aac", title = release), AudioTrackDto(streamIndex = 4),
        )
        assertEquals(listOf("DTS 5.1", "DTS 5.1 2", "AAC Stereo", "Stereo"), tracks.audioTrackInfos().map { it.label })
        assertEquals(listOf("1", "2", "3", "4"), tracks.audioTrackInfos().map { it.id })
        assertEquals("Track 1", listOf(AudioTrackDto(streamIndex = 7, channels = 0)).audioTrackInfos().single().label)
    }

    @Test
    fun `a release's file name is not the name of a track`() {
        fun audio(title: String) = listOf(AudioTrackDto(streamIndex = 1, codec = "dts", channels = 6, language = "eng", languageName = "English", title = title)).audioTrackInfos().single().label
        for (title in listOf(release, "some_film_2005_dvd", "My Film 1080p WEB x265", "Film (2160p HEVC)", "Film 720p WEBRip")) assertEquals("English (dts) 5.1", audio(title), title)
        for (title in listOf("DTS-HD MA 5.1", "Commentary 1080p", "Director's cut, x264", "Mr. and Mrs. Smith Jr.")) assertEquals("$title (dts) 5.1", audio(title), title)
    }

    @Test
    fun `tracks that would read the same are numbered`() {
        fun english(id: String, forced: Boolean = false) = PlaybackSubtitleTrackDto(trackId = id, language = "eng", languageName = "English", title = release, isForced = forced)
        assertEquals(listOf("English", "English · Forced", "English 2", "English 3"), listOf(english("a"), english("b", forced = true), english("c"), english("d")).subtitleTrackInfos().map { it.label })
        val audio = listOf(1, 2).map { AudioTrackDto(streamIndex = it, codec = "ac3", channels = 6, language = "eng", languageName = "English") }
        assertEquals(listOf("English (ac3) 5.1", "English 2 (ac3) 5.1"), audio.audioTrackInfos().map { it.label })
    }

    @Test
    fun `the player's own sound tracks take the server's names when there are as many`() {
        val own = listOf(TrackInfo("a1", release), TrackInfo("a2", release))
        val server = listOf(
            AudioTrackDto(streamIndex = 2, codec = "ac3", channels = 2, language = "fra", languageName = "French"),
            AudioTrackDto(streamIndex = 1, codec = "dts", channels = 6, language = "eng", languageName = "English", title = release),
        )
        assertEquals(listOf("a1" to "English (dts) 5.1", "a2" to "French (ac3) Stereo"), own.audioLabelledBy(server).map { it.id to it.label })
        assertEquals(listOf("Track 1", "Track 2"), own.audioLabelledBy(server.take(1)).map { it.label })
    }

    @Test
    fun `the player's own names lose the release too when the server has none to give`() {
        val own = listOf(TrackInfo("t1", "$release - [English]"), TrackInfo("t2", "$release · eng", language = "eng"), TrackInfo("t3", release), TrackInfo("t4", "Commentary"))
        assertEquals(listOf("English", "ENG", "Track 3", "Commentary"), own.labelledBy(emptyList()).map { it.label })
    }

    @Test
    fun `tagged audio tracks keep their title or language`() {
        val tracks = listOf(AudioTrackDto(streamIndex = 1, language = "eng", title = "Commentary"), AudioTrackDto(streamIndex = 2, language = "jpn", languageName = "Japanese"))
        assertEquals(listOf("Commentary Stereo", "Japanese Stereo"), tracks.audioTrackInfos().map { it.label })
    }

    @Test
    fun `untagged subtitle tracks are told apart`() {
        val subs = listOf(PlaybackSubtitleTrackDto(trackId = "a"), PlaybackSubtitleTrackDto(trackId = "b", isDefault = true), PlaybackSubtitleTrackDto(trackId = "c", language = "eng", languageName = "English"))
        assertEquals(listOf("Track 1", "Track 2", "English"), subs.subtitleTrackInfos().map { it.label })
    }

    @Test
    fun `forced and SDH tracks say so`() {
        val subs = listOf(
            PlaybackSubtitleTrackDto(trackId = "a", language = "eng", languageName = "English", isForced = true),
            PlaybackSubtitleTrackDto(trackId = "b", language = "eng", languageName = "English", isHearingImpaired = true),
        )
        assertEquals(listOf("English · Forced", "English · SDH"), subs.subtitleTrackInfos().map { it.label })
    }

    @Test
    fun `a track says forced once, however its file spells it`() {
        for (title in listOf("Forced", "FORCED", "forced", null)) {
            val track = PlaybackSubtitleTrackDto(trackId = "a", title = title, language = "eng", languageName = "English", isForced = true, isDefault = true)
            assertEquals("English · Forced", listOf(track).subtitleTrackInfos().single().label, title)
        }
        val named = PlaybackSubtitleTrackDto(trackId = "a", title = "English (Forced)", language = "eng", languageName = "English", isForced = true, isDefault = true)
        assertEquals("English (Forced)", listOf(named).subtitleTrackInfos().single().label)
    }

    @Test
    fun `the player's own tracks take the server's names when they line up`() {
        val vlc = listOf(TrackInfo("t1", "Track 1"), TrackInfo("t2", "Track 2"))
        val server = listOf(
            PlaybackSubtitleTrackDto(streamIndex = 4, language = "fre", languageName = "French", isForced = true),
            PlaybackSubtitleTrackDto(streamIndex = 3, language = "eng", languageName = "English"),
        )
        val named = vlc.labelledBy(server)
        assertEquals(listOf("English", "French · Forced"), named.map { it.label })
        assertEquals(listOf("t1", "t2"), named.map { it.id }, "selection still goes by the player's own ids")
        assertEquals(vlc, vlc.labelledBy(server.take(1)), "a list that does not line up is not guessed at")
    }

    @Test
    fun `a title that names nothing gives way to the language`() {
        val subs = listOf(
            PlaybackSubtitleTrackDto(trackId = "a", title = "Track 3", language = "eng", languageName = "English"),
            PlaybackSubtitleTrackDto(trackId = "b", title = "SubRip", language = "fre", languageName = "French"),
            PlaybackSubtitleTrackDto(trackId = "c", title = "English (Commentary)", language = "eng"),
            PlaybackSubtitleTrackDto(trackId = "d", title = "Subtitle", language = null),
        )
        assertEquals(listOf("English", "French", "English (Commentary)", "Subtitle"), subs.subtitleTrackInfos().map { it.label })
    }

    @Test
    fun `a title that names a variant keeps the language beside it`() {
        val subs = listOf(
            PlaybackSubtitleTrackDto(trackId = "a", title = "European", language = "spa", languageName = "Spanish"),
            PlaybackSubtitleTrackDto(trackId = "b", title = "Latin American", language = "spa", languageName = "Spanish"),
            PlaybackSubtitleTrackDto(trackId = "c", title = "SDH", language = "eng", languageName = "English", isHearingImpaired = true),
            PlaybackSubtitleTrackDto(trackId = "d", title = "Spanish (Castilian)", language = "spa"),
        )
        assertEquals(
            listOf("Spanish · European", "Spanish · Latin American", "English · SDH", "Spanish (Castilian)"),
            subs.subtitleTrackInfos().map { it.label },
        )
    }

    @Test
    fun `a language the server could not name shows as its code`() {
        val subs = listOf(PlaybackSubtitleTrackDto(trackId = "a", language = "xyz"), PlaybackSubtitleTrackDto(trackId = "b", language = "pt-BR"))
        assertEquals(listOf("XYZ", "PT-BR"), subs.subtitleTrackInfos().map { it.label })
        assertEquals(listOf("XYZ Stereo"), listOf(AudioTrackDto(streamIndex = 1, language = "xyz")).audioTrackInfos().map { it.label })
    }

    @Test
    fun `a forced track is shown unasked only in a language the viewer reads`() {
        val vlc = listOf(TrackInfo("t1", "Track 1"), TrackInfo("t2", "Track 2"))
        fun shown(forcedLanguage: String?, vararg reads: String, heard: String? = null) = vlc.unaskedBy(
            listOf(
                PlaybackSubtitleTrackDto(streamIndex = 2, language = forcedLanguage, isForced = true),
                PlaybackSubtitleTrackDto(streamIndex = 3, language = "eng"),
            ),
            foreignAudio = false,
            languages = reads.toList(),
            audioLanguage = heard,
        )?.id
        assertEquals(null, shown("cze", "eng"), "Czech forced under English")
        assertEquals("t1", shown("en", "eng"))
        assertEquals("t1", shown("eng", "fre", "eng"), "the audio language is read too")
        assertEquals("t1", shown(null, "eng"), "an untagged forced track is given the benefit of the doubt")
        assertEquals("t1", shown("cze"), "no language preference and untagged audio, nothing to rule it out")
        assertEquals(null, shown("fre", heard = "eng"), "with no preference, English audio says the viewer reads English")
        assertEquals("t1", shown("en", heard = "eng"))
        assertEquals(null, shown("eng", "fre", heard = "eng"), "a preference outranks the audio heard")
    }
}
