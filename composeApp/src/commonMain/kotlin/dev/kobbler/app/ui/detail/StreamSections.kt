package dev.kobbler.app.ui.detail

import dev.kobbler.app.data.StreamOption
import dev.kobbler.app.data.StreamSearchResult
import dev.kobbler.app.ui.player.PLAYBACK_FAILED

internal data class StreamSection(val title: String?, val options: List<StreamOption>)

/** A row of the list: one release, and how many more listings of it there are. */
internal data class StreamListing(val option: StreamOption, val copies: Int)

internal val StreamOption.releaseId: String get() = copyOf ?: id

/** One row per release: the copy playing if there is one, else the best, in the best one's place. */
internal fun List<StreamOption>.foldCopies(playing: StreamOption?): List<StreamListing> =
    groupBy { it.releaseId }.values.map { copies ->
        StreamListing(copies.firstOrNull { it.sameCopyAs(playing) } ?: copies.first(), copies.size - 1)
    }

private fun groupTitle(group: String?): String? = when (group) {
    "played" -> "Played before"
    "available" -> "Available"
    "uncached" -> "Needs downloading"
    "failed" -> "Previously failed"
    else -> null
}

private const val REPORTED_TITLE = "Reported bad"

/**
 * One section a heading, in the order the server first names them.
 * Copies the viewer reported are gathered last, wherever they ranked among the failed.
 */
internal fun streamSections(options: List<StreamOption>): List<StreamSection> {
    val (reported, rest) = options.partition { it.reportedBad }
    return rest.groupBy { groupTitle(it.group) }.map { (title, listed) -> StreamSection(title, listed) } +
        listOfNotNull(reported.takeIf { it.isNotEmpty() }?.let { StreamSection(REPORTED_TITLE, it) })
}

internal fun StreamSearchResult.withReport(option: StreamOption, bad: Boolean): StreamSearchResult = copy(
    options = options.map {
        if (it.releaseId != option.releaseId) it
        else it.copy(reportedBad = bad, playback = PLAYBACK_FAILED.takeIf { bad }, group = it.group.takeUnless { g -> !bad && g == "failed" })
    },
)
