package dev.kobbler.app.ui.player

import dev.kobbler.app.data.AudioTrackDto
import dev.kobbler.app.data.PlaybackSubtitleTrackDto
import dev.kobbler.kobplayer.TrackInfo

private data class TrackLabel(val name: String, val detail: String = "")

/** Tracks that would read the same are numbered. */
private fun List<TrackLabel>.numbered(): List<String> {
    val seen = mutableMapOf<TrackLabel, Int>()
    return map { label ->
        val nth = (seen[label] ?: 0) + 1
        seen[label] = nth
        if (nth > 1) "${label.name} $nth${label.detail}" else label.name + label.detail
    }
}

internal fun List<AudioTrackDto>.audioTrackInfos(): List<TrackInfo> {
    val labels = mapIndexed { i, track -> track.label(i) }.numbered()
    return zip(labels) { track, label -> TrackInfo(id = track.streamIndex.toString(), label = label, language = track.language) }
}

private fun AudioTrackDto.label(position: Int): TrackLabel {
    val layout = when (channels) { 1 -> "Mono"; 2 -> "Stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> null }
    val name = givenName(title) ?: spokenName(languageName, language)
    if (name == null) return TrackLabel(listOfNotNull(codec.uppercase().ifBlank { null }, layout).joinToString(" ").ifEmpty { "Track ${position + 1}" })
    return TrackLabel(name, listOfNotNull(codec.ifBlank { null }?.let { "($it)" }, layout).joinToString("") { " $it" })
}

internal fun List<PlaybackSubtitleTrackDto>.subtitleTrackInfos(): List<TrackInfo> {
    val labels = mapIndexed { i, track -> track.label(i) }.numbered()
    return zip(labels) { track, label -> TrackInfo(id = track.trackId ?: "", label = label, language = track.language) }
}

/** The player's own sound tracks under the server's names, on the same terms as [labelledBy]. */
internal fun List<TrackInfo>.audioLabelledBy(server: List<AudioTrackDto>): List<TrackInfo> {
    if (server.size != size) return withoutReleaseNames()
    return zip(server.sortedBy { it.streamIndex }.audioTrackInfos()) { own, named -> own.copy(label = named.label, language = named.language ?: own.language) }
}

/**
 * The player's own subtitle tracks under the names the server read for them. The player
 * lists a container's tracks in stream order, so they line up by position — and only
 * when the counts agree is that worth trusting.
 */
internal fun List<TrackInfo>.labelledBy(server: List<PlaybackSubtitleTrackDto>): List<TrackInfo> {
    val ordered = alignedWith(server) ?: return withoutReleaseNames()
    return zip(ordered.subtitleTrackInfos()) { own, named -> own.copy(label = named.label, language = named.language ?: own.language) }
}

// VLC writes "title - [language]", mpv "title · code".
private val TitleEnd = Regex(""" - \[| · """)
private val OwnLanguage = Regex("""\[([^]]+)]\s*$""")

private fun List<TrackInfo>.withoutReleaseNames(): List<TrackInfo> {
    val labels = mapIndexed { i, own ->
        if (!isReleaseName(own.label.split(TitleEnd).first())) TrackLabel(own.label)
        else TrackLabel(OwnLanguage.find(own.label)?.groupValues?.get(1) ?: spokenName(null, own.language) ?: "Track ${i + 1}")
    }.numbered()
    return zip(labels) { own, label -> own.copy(label = label) }
}

/**
 * The track shown without being asked for: a forced one in a language the viewer reads (with
 * none set, the language of the audio playing), otherwise their first language under audio
 * in another. A track the release merely
 * flags default is not it. Mirrors the server's `decide_subtitles`.
 */
internal fun List<TrackInfo>.unaskedBy(
    server: List<PlaybackSubtitleTrackDto>,
    foreignAudio: Boolean,
    languages: List<String>,
    audioLanguage: String?,
): TrackInfo? {
    val ordered = alignedWith(server) ?: return null
    val reads = languages.ifEmpty { listOfNotNull(audioLanguage?.takeUnless(::isUntagged)) }
    // Releases ship a forced track per dubbed language; one the viewer can't read translates nothing.
    val forced = ordered.indexOfFirst { track ->
        track.isForced && (isUntagged(track.language) || reads.isEmpty() || reads.any { sameLanguage(track.language, it) })
    }
    val wanted = if (forced < 0 && foreignAudio) ordered.indexOfFirst { sameLanguage(it.language, languages.firstOrNull()) } else forced
    return getOrNull(wanted)
}

private fun List<TrackInfo>.alignedWith(server: List<PlaybackSubtitleTrackDto>) =
    server.sortedBy { it.streamIndex }.takeIf { it.size == size }

// What muxers write when they have nothing to say: "Track 3", "Subtitle 2", "SubRip".
private val GenericTitle = Regex("""(?i)\s*((track|subtitles?|subs?|stream|text)\s*#?\s*[\d:]*|subrip|srt|ass|ssa|pgs|vobsub|webvtt|mov_text)\s*""")

private val Resolution = Regex("""(?i)\b(480|720|1080|2160)[pi]\b""")
private val ReleaseWord = Regex("""(?i)\b(blu-?ray|web|web-?rip|web-?dl|hdtv|[xh]\.?26[45]|hevc)\b""")

/** Some files carry their release's file name as the title of every track. */
private fun isReleaseName(title: String): Boolean =
    (title.none { it.isWhitespace() } && title.count { it == '.' || it == '_' } >= 3) || (Resolution.containsMatchIn(title) && ReleaseWord.containsMatchIn(title))

private fun givenName(title: String?): String? = title?.takeIf { it.isNotBlank() && !isReleaseName(it) }

private fun PlaybackSubtitleTrackDto.label(position: Int): TrackLabel {
    val lang = language?.takeIf { it.isNotBlank() }
    val langName = spokenName(languageName, lang)
    val given = givenName(title)
    val named = given?.takeIf { !(GenericTitle.matches(it) && lang != null) && !(isForced && it.trim().equals("forced", ignoreCase = true)) }
    // "European" and "Latin American" are two Spanish tracks, not two languages.
    val namesLanguage = named != null && named.split(Regex("[^\\p{L}]+")).any { sameLanguage(it, lang) }
    val name = if (named != null && langName != null && !namesLanguage) "$langName · $named" else named ?: langName ?: given?.takeUnless { isForced } ?: "Track ${position + 1}"
    return TrackLabel(name, buildString {
        if (isForced && named?.contains("forced", ignoreCase = true) != true) append(" · Forced")
        if (isHearingImpaired && named?.contains("SDH", ignoreCase = true) != true) append(" · SDH")
    })
}

// The server names the languages it recognises; any other code is shown as the code.
private fun spokenName(name: String?, code: String?): String? =
    name?.takeIf { it.isNotBlank() } ?: code?.takeIf { it.isNotBlank() }?.uppercase()
