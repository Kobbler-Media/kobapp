package dev.kobbler.app.ui.dashboard.iptv

import androidx.compose.runtime.Immutable
import dev.kobbler.app.data.IptvAlwaysOn
import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.data.IptvEvent
import dev.kobbler.app.data.IptvSchedule
import dev.kobbler.app.data.IptvSource
import dev.kobbler.app.data.LiveFollowAiring
import dev.kobbler.app.ui.dashboard.livetv.GuideCell
import dev.kobbler.app.ui.dashboard.livetv.guideCells
import dev.kobbler.app.ui.dashboard.livetv.parseLiveInstant
import dev.kobbler.app.ui.dashboard.livetv.toShow
import kotlin.time.Instant

/** What the programme window is open on. */
@Immutable
internal sealed interface IptvPick {
    data class Event(val event: IptvEvent) : IptvPick

    data class Marathon(val show: IptvAlwaysOn) : IptvPick

    data class Programme(val channel: IptvChannel, val cell: GuideCell?) : IptvPick
}

@Immutable
internal data class IptvRow(val channel: IptvChannel, val cells: List<GuideCell>)

internal fun IptvSchedule.toRow() = IptvRow(channel, guideCells(programmes.mapNotNull { it.toShow() }))

/** [show] names a channel that plays nothing else. */
internal fun IptvSource.toChannel(show: String? = null) = IptvChannel(id = id, name = show ?: name, iconUrl = null, category = null, language = null, country = null)

/** Teams are followed by name wherever it turns up; an event without two sides, by its own. */
internal val IptvEvent.followable: List<String> get() = sides.ifEmpty { listOf(title) }

internal fun IptvEvent.isLive(now: Instant): Boolean = live || (parseLiveInstant(startsAt)?.let { it <= now } ?: false)

internal fun IptvEvent.matches(query: String): Boolean =
    (listOfNotNull(competition, title) + sides).any { it.contains(query, ignoreCase = true) }

/** What is followed on the IPTV side: matches as their own cards, then programmes and round-the-clock channels. */
@Immutable
internal data class IptvFollowing(val events: List<IptvEvent>, val airings: List<LiveFollowAiring>) {
    val isEmpty get() = events.isEmpty() && airings.isEmpty()
}

private fun LiveFollowAiring.toEvent(): IptvEvent? = IptvEvent(
    key = key, title = title, sides = sides, competition = subtitle, startsAt = startTime ?: return null, live = live,
    channels = channels.ifEmpty { listOf(IptvSource(channelId, channelName)) },
)

internal fun iptvFollowing(events: List<IptvEvent>, airings: List<LiveFollowAiring>, isFollowed: (String) -> Boolean): IptvFollowing {
    val listed = events.filter { event -> (event.sides + event.title).any(isFollowed) }
    val known = listed.flatMapTo(mutableSetOf()) { event -> event.channels.map { it.id } }
    // The airings look further ahead than the page's list of matches.
    val mine = listed + airings.filter { it.source == LiveFollowAiring.Event && it.channelId !in known }.distinctBy { it.key }.mapNotNull { it.toEvent() }
    return IptvFollowing(
        events = mine,
        airings = airings.filter { it.source != LiveFollowAiring.Tuner && it.source != LiveFollowAiring.Event }.distinctBy { it.key },
    )
}
