package dev.kobbler.app.ui.dashboard.home

import androidx.compose.runtime.Immutable
import dev.kobbler.app.data.DiscoverSection
import dev.kobbler.app.data.ForYouItem
import dev.kobbler.app.data.HomeBlock
import dev.kobbler.app.data.HomeData
import dev.kobbler.app.data.MediaType
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.RecentlyAddedItem
import dev.kobbler.app.data.StremioContinueItem
import dev.kobbler.app.data.UpNextItem
import dev.kobbler.app.data.shows
import dev.kobbler.app.theme.Section
import dev.kobbler.app.ui.components.Spotlight
import dev.kobbler.app.ui.components.spotlight

/** A row of Home under the hero, the same on every form factor. */
@Immutable
internal sealed interface HomeRow {
    val key: String
    val title: String
    val spotlights: List<Spotlight>

    data class Continue(override val title: String, val queue: UpNextQueue) : HomeRow {
        override val key = "continue"
        override val spotlights get() = queue.items.map { it.spotlight() }
    }

    data class Upcoming(val queue: UpcomingQueue, val calendar: Boolean) : HomeRow {
        override val key = "upcoming"
        override val title = "Coming up"
        override val spotlights get() = queue.items.map { it.spotlight() }
    }

    data class Posters(override val key: String, override val title: String, val items: List<RecentlyAddedItem>, val ends: List<Section> = emptyList()) : HomeRow {
        override val spotlights get() = items.map { it.spotlight() }
    }

    data class Stremio(val items: List<StremioContinueItem>) : HomeRow {
        override val key = "stremio"
        override val title = StremioContinueTitle
        override val spotlights get() = items.map { it.item.spotlight() }
    }

    data class ForYou(val items: List<ForYouItem>) : HomeRow {
        override val key = "foryou"
        override val title = ForYouTitle
        override val spotlights get() = items.map { it.item.spotlight() }
    }

    data class Discover(override val key: String, val section: DiscoverSection) : HomeRow {
        override val title = section.title
        override val spotlights get() = section.items.map { it.spotlight() }
    }

    data class Browse(val kind: BrowseKind, val tiles: List<BrowseTile>) : HomeRow {
        override val key = "browse-${kind.name}"
        override val title = kind.title
        override val spotlights get() = emptyList<Spotlight>()
    }

    data class Live(override val key: String, override val title: String, val items: List<LiveCard>) : HomeRow {
        override val spotlights get() = items.map { it.spotlight() }
    }
}

internal const val RecentRowKey = "recent"

internal fun continueTitle(items: List<UpNextItem>): String {
    val kinds = items.mapTo(mutableSetOf()) { it.mediaType }
    return when {
        kinds.isEmpty() || (kinds - ReadingKinds).isNotEmpty() -> "Up next"
        kinds == ReadingKinds -> "Keep reading and listening"
        MediaType.Audiobook in kinds -> "Keep listening"
        else -> "Keep reading"
    }
}

private val ReadingKinds = setOf(MediaType.Book, MediaType.Audiobook)

/** What the hero is about, [lead], and what else is half finished. */
internal class HomeLead(val lead: UpNextQueue, val other: UpNextQueue, val watching: Boolean) {
    val otherBlock get() = if (watching) HomeBlock.Reading else HomeBlock.Watching
}

internal fun homeLead(watching: UpNextQueue, reading: UpNextQueue, menu: List<MenuEntry>): HomeLead {
    val readingFirst = reading.items.isNotEmpty() &&
        (watching.items.isEmpty() || HomeBlock.Reading.placeIn(menu) < HomeBlock.Watching.placeIn(menu))
    return if (readingFirst) HomeLead(reading, watching, false) else HomeLead(watching, reading, true)
}

/** Every row under the hero, each block of them where the person's menu puts it. */
internal fun homeRows(
    data: HomeData,
    lead: HomeLead,
    upcoming: UpcomingQueue,
    live: List<HomeRow.Live>,
    menu: List<MenuEntry>,
): List<HomeRow> {
    fun rowsOf(block: HomeBlock): List<HomeRow> = buildList {
        if (block == lead.otherBlock && lead.other.items.isNotEmpty()) {
            add(HomeRow.Continue(continueTitle(lead.other.items), lead.other))
        }
        data.shelves.filter { it.block == block }.forEach { add(HomeRow.Posters(it.key, it.title, it.items)) }
        when (block) {
            HomeBlock.Watching -> {
                if (data.recentlyAdded.isNotEmpty()) add(HomeRow.Posters(RecentRowKey, "Recently added to your library", data.recentlyAdded, recentEnds(data.recentlyAdded, menu)))
                if (upcoming.items.isNotEmpty()) add(HomeRow.Upcoming(upcoming, calendar = menu.shows("calendar")))
                if (data.stremioContinue.isNotEmpty()) add(HomeRow.Stremio(data.stremioContinue))
                if (data.forYou.isNotEmpty()) add(HomeRow.ForYou(data.forYou))
                data.sections.forEachIndexed { i, section -> add(HomeRow.Discover("section-$i", section)) }
            }
            HomeBlock.Live -> addAll(live)
            HomeBlock.Sports, HomeBlock.Reading -> Unit
        }
    }
    return HomeBlock.entries.sortedBy { it.placeIn(menu) }.flatMap(::rowsOf)
}

/** Films and shows have a page each, so a row with both ends in two cards. */
private fun recentEnds(items: List<RecentlyAddedItem>, menu: List<MenuEntry>): List<Section> = listOfNotNull(
    Section.Movies.takeIf { menu.shows("movies") && items.any { it.itemType == "movie" } },
    Section.Tv.takeIf { menu.shows("tv") && items.any { it.itemType == "episode" } },
)

private val Folders = arrayOf("movies", "tv", "sports", "books", "audiobooks")

/** What an empty Home asks for, going by the sections that are on. */
internal fun firstSteps(menu: List<MenuEntry>): String {
    val steps = listOfNotNull(
        "add a media folder".takeIf { menu.shows(*Folders) },
        "connect a tuner".takeIf { menu.shows("livetv") },
        "add an IPTV source".takeIf { menu.shows("iptv") },
    )
    if (steps.isEmpty()) return "Every section is hidden. Turn some back on in Settings, under Your menu."
    val list = if (steps.size > 1) steps.dropLast(1).joinToString(", ") + " or " + steps.last() else steps.single()
    return list.replaceFirstChar { it.uppercase() } + " on kobbler's web page, and this page fills up."
}
