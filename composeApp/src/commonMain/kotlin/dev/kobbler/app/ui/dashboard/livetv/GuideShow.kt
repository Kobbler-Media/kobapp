package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.runtime.Immutable
import dev.kobbler.app.data.ArtTint
import dev.kobbler.app.data.IptvEpgEntry
import dev.kobbler.app.data.LiveChannel
import dev.kobbler.app.data.LiveGuideChannel
import dev.kobbler.app.data.LiveGuideEntry
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val ShortShow = 15.minutes
private val LongestCard = 60.minutes
// Feeds round their times; a minute between two shows is not a break in the schedule.
private val RunSlack = 1.minutes
private val UntitledKey = ProgrammeTitle("No title available").key

/** One programme, whichever feed it came from. */
@Immutable
internal data class GuideShow(
    val id: String,
    val title: String,
    val start: Instant,
    val end: Instant,
    val episode: String? = null,
    val synopsis: String? = null,
    val genres: List<String> = emptyList(),
    val imageUrl: String? = null,
    val tint: ArtTint? = null,
    val recordingId: String? = null,
    val recording: Boolean = false,
    val recordable: Boolean = false,
) {
    val matchTitle = ProgrammeTitle(title)

    fun isOn(now: Instant) = now >= start && now < end
}

/** What the guide draws and the remote stops on: a programme, or a run of short ones. */
@Immutable
internal data class GuideCell(val shows: List<GuideShow>, val start: Instant, val end: Instant) {
    val id: String get() = shows.first().id
    val isRun: Boolean get() = shows.size > 1
    val title: String = cardTitle(shows)
    private val pictured = shows.firstOrNull { it.imageUrl != null }
    val imageUrl: String? get() = pictured?.imageUrl
    val tint: ArtTint? = (pictured ?: shows.firstOrNull { it.tint != null })?.tint

    fun isOn(now: Instant) = now >= start && now < end

    fun showAt(now: Instant): GuideShow? = shows.firstOrNull { it.isOn(now) }
}

@Immutable
internal data class GuideRow(val channel: LiveChannel, val cells: List<GuideCell>)

private fun cardTitle(shows: List<GuideShow>): String {
    val titles = shows.map { it.title }.distinct()
    return when (titles.size) {
        1 -> titles[0]
        2 -> "${titles[0]} and ${titles[1]}"
        else -> "${titles[0]}, ${titles[1]} and ${titles.size - 2} more"
    }
}

/** Lays a channel's programmes end to end: no two overlap, and runs of short ones share a card. */
internal fun guideCells(shows: List<GuideShow>): List<GuideCell> {
    val ordered = shows
        .filter { it.end > it.start && it.matchTitle.words.isNotEmpty() && it.matchTitle.key != UntitledKey }
        .sortedWith(compareBy<GuideShow> { it.start }.thenByDescending { it.end })
        .distinctBy { it.start }
        .distinctBy { it.id }
    val cells = ArrayList<GuideCell>(ordered.size)
    val run = ArrayList<GuideCell>()
    fun flush() {
        if (run.isNotEmpty()) cells += GuideCell(run.map { it.shows.single() }, run.first().start, run.last().end)
        run.clear()
    }
    ordered.forEachIndexed { i, show ->
        val next = ordered.getOrNull(i + 1)
        val cell = GuideCell(listOf(show), show.start, if (next != null) minOf(show.end, next.start) else show.end)
        if (cell.end - cell.start > ShortShow) {
            flush()
            cells += cell
            return@forEachIndexed
        }
        if (run.isNotEmpty() && (cell.start - run.last().end > RunSlack || cell.end - run.first().start > LongestCard)) flush()
        run += cell
    }
    flush()
    return cells
}

internal fun LiveGuideChannel.toRow() = GuideRow(channel, guideCells(entries.mapNotNull { it.toShow() }))

internal fun LiveGuideEntry.toShow(): GuideShow? {
    val start = parseLiveInstant(startTime) ?: return null
    return GuideShow(
        id = id,
        title = title,
        start = start,
        end = parseLiveInstant(endTime) ?: return null,
        episode = listOfNotNull(episodeNumber, episodeTitle).joinToString(" · ").ifEmpty { null },
        synopsis = synopsis,
        genres = genres,
        imageUrl = imageUrl ?: posterUrl,
        tint = tint,
        recordingId = recordingId,
        recording = recordingStatus == "recording",
        recordable = true,
    )
}

internal fun IptvEpgEntry.toShow(): GuideShow? {
    val start = parseLiveInstant(startTime) ?: return null
    return GuideShow(
        id = id,
        title = title.orEmpty(),
        start = start,
        end = parseLiveInstant(stopTime) ?: return null,
        synopsis = description,
        genres = categories,
        imageUrl = imageUrl,
        tint = tint,
    )
}
