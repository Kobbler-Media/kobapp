package dev.kobbler.app.ui.dashboard

import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.data.SearchHitDto
import dev.kobbler.app.data.WallItem

internal enum class SearchSource(val failed: String) {
    Wall("Library"),
    Videos("More films and shows"),
    Books("More books"),
    Live("Live TV"),
    Iptv("IPTV"),
}

/** The answer of a source that is asked after the wall, which is read under it. */
internal sealed interface LateResults {
    val isEmpty: Boolean

    data class Titles(val source: SearchSource, val items: List<DiscoverItem>) : LateResults {
        override val isEmpty get() = items.isEmpty()
    }

    data class Live(val results: LiveSearchResults) : LateResults {
        override val isEmpty get() = results.channels.isEmpty() && results.airings.isEmpty()
    }

    data class Iptv(val channels: List<IptvChannel>) : LateResults {
        override val isEmpty get() = channels.isEmpty()
    }
}

/** What one search shows in one scope. Titles are posters; seasons and episodes are rows under them. */
internal data class SearchWall(val titles: List<WallItem>, val parts: List<SearchHitDto>, val late: List<LateResults>) {
    val isEmpty: Boolean get() = titles.isEmpty() && parts.isEmpty() && late.isEmpty()

    /** How many there are in all, for the scope's chip. */
    val size: Int
        get() = titles.size + parts.size + late.sumOf {
            when (it) {
                is LateResults.Titles -> 0
                is LateResults.Live -> it.results.channels.size + it.results.airings.size
                is LateResults.Iptv -> it.channels.size
            }
        }

    val firstKey: String?
        get() = titles.firstOrNull()?.focusKey
            ?: parts.firstOrNull()?.focusKey
            ?: when (val first = late.firstOrNull()) {
                is LateResults.Titles -> first.items.first().focusKey
                is LateResults.Live -> first.results.channels.firstOrNull()?.let { "live.ch.${it.id}" } ?: "live.air.${first.results.airings.first().entry.id}"
                is LateResults.Iptv -> "iptv.ch.${first.channels.first().id}"
                null -> null
            }
}

internal val SearchHitDto.focusKey: String get() = "lib.$type.$id"
internal val DiscoverItem.focusKey: String get() = "disc.$listKey"
internal val WallItem.focusKey: String
    get() = when (this) {
        is WallItem.Library -> hit.focusKey
        is WallItem.Known -> item.focusKey
    }

/**
 * [late] titles already on the wall are left out of it, and lend their art to those that had none:
 * a poster that fills in moves nothing, a second copy would.
 */
internal fun searchWall(wall: List<WallItem>, late: List<LateResults>, scope: SearchScope): SearchWall {
    val found = late.filterIsInstance<LateResults.Titles>().flatMap { it.items }
    val art = found.filter { it.posterUrl.isNotBlank() }.associate { it.listKey to it.posterUrl }
    val shown = wall.flatMapTo(mutableSetOf()) { it.identities() }
    val shows = wall.mapNotNullTo(mutableSetOf()) { entry -> (entry as? WallItem.Library)?.hit?.takeIf { it.type == "tv_show" }?.id }
    val (parts, titles) = wall
        .filter { scope.includes(it) }
        .map { entry ->
            val poster = (entry as? WallItem.Known)?.takeIf { it.item.posterUrl.isBlank() }?.let { art[it.item.listKey] }
            if (poster == null) entry else WallItem.Known(entry.item.copy(posterUrl = poster))
        }
        .partition { it is WallItem.Library && it.hit.type in PartTypes }
    return SearchWall(
        titles = titles,
        // Every season and episode carries its show's name, so a show that is listed stands for them.
        parts = parts.map { (it as WallItem.Library).hit }.filterNot { it.showId in shows },
        late = late.mapNotNull { results ->
            when (results) {
                is LateResults.Titles -> results.copy(
                    items = results.items.filter { scope.includes(WallItem.Known(it)) && it.identities().none(shown::contains) }.distinctBy { it.listKey },
                )
                is LateResults.Live -> results.takeIf { scope.covers(SearchScope.LiveTv) }
                is LateResults.Iptv -> results.takeIf { scope.covers(SearchScope.Iptv) }
            }?.takeUnless { it.isEmpty }
        },
    )
}

/** The names a title goes by: its number at the source, and its title with its year or author. */
private fun WallItem.identities(): List<String> = when (this) {
    is WallItem.Known -> item.identities()
    is WallItem.Library -> when (hit.type) {
        "movie" -> listOf(named("movie", hit.title, hit.year))
        "tv_show" -> listOf(named("tv", hit.title, hit.year))
        "book" -> hit.authors.orEmpty().map { named("book", hit.title, it) }
        else -> emptyList()
    }
}

private fun DiscoverItem.identities(): List<String> =
    listOf(listKey) + if (mediaType == "book") authors.map { named("book", title, it) } else listOf(named(mediaType, title, year))

private fun named(type: String, title: String?, by: Any?): String = "$type|${plain(title)}|${plain(by?.toString())}"

private val Gaps = Regex("[^\\p{L}\\p{N}]+")

private fun plain(text: String?): String = text.orEmpty().lowercase().replace(Gaps, " ").trim()

private val PartTypes = setOf("tv_season", "tv_episode")
