package dev.kobbler.app.ui.dashboard

import dev.kobbler.app.data.SearchHitDto
import dev.kobbler.app.data.TitleKind
import dev.kobbler.app.data.WallItem
import dev.kobbler.app.ui.navigation.Destination

enum class SearchScope(val label: String, val placeholder: String) {
    All("All", "Search movies, TV, books, authors…"),
    Movies("Movies", "Search movies…"),
    Tv("TV", "Search TV shows…"),
    Sports("Sports", "Search sports…"),
    Books("Books", "Search books and authors…"),
    LiveTv("Live TV", "Search channels and the TV guide…"),
    Iptv("IPTV", "Search IPTV channels…"),
    ;

    internal fun includes(entry: WallItem): Boolean = when (this) {
        All -> listOf(Movies, Tv, Sports, Books).any { it.includes(entry) }
        Movies -> entry.kind == "movie" || entry.kind == "person"
        Tv -> entry.kind in TvTypes || entry.kind == "person"
        Sports -> entry.kind == "sport"
        Books -> entry.kind in BookTypes
        LiveTv, Iptv -> false
    }

    internal fun covers(other: SearchScope): Boolean = this == other || this == All

    val suggestionMediaTypes: Set<String>
        get() = when (this) {
            All -> setOf("movie", "tv", "book")
            Movies -> setOf("movie")
            Tv -> setOf("tv")
            Sports -> setOf("sports")
            Books -> setOf("book")
            LiveTv -> setOf("livetv")
            Iptv -> setOf("iptv")
        }

    /** The kind a genre, score or year can narrow here; null where nothing has them. */
    fun narrows(scopes: List<SearchScope>): TitleKind? = when (this) {
        Movies -> TitleKind.Movies
        Tv -> TitleKind.Shows
        All -> when {
            Movies in scopes && Tv in scopes -> TitleKind.All
            Movies in scopes -> TitleKind.Movies
            Tv in scopes -> TitleKind.Shows
            else -> null
        }
        Sports, Books, LiveTv, Iptv -> null
    }

    companion object {
        fun forTab(tab: Destination.Tab): SearchScope = when (tab) {
            Destination.Tab.Movies -> Movies
            Destination.Tab.TvShows -> Tv
            Destination.Tab.Sports -> Sports
            Destination.Tab.Books, Destination.Tab.Audiobooks -> Books
            Destination.Tab.LiveTv -> LiveTv
            Destination.Tab.Iptv -> Iptv
            else -> All
        }
    }
}

/** A wall entry's type in the library's words. Sports leagues are shows to the server; a reader looking for TV does not expect them there. */
internal val WallItem.kind: String
    get() = when (this) {
        is WallItem.Library -> hit.kindShown
        is WallItem.Known -> if (item.mediaType == "tv") "tv_show" else item.mediaType
    }

internal val SearchHitDto.kindShown: String get() = if (type == "tv_show" && kind == "sport") "sport" else type

private val TvTypes = setOf("tv_show", "tv_season", "tv_episode")
private val BookTypes = setOf("book", "author", "series")

internal const val LiveChannelResultType = "live_channel"
internal const val IptvChannelResultType = "iptv_channel"
