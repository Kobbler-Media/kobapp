package dev.kobbler.app.ui.dashboard

import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.data.SearchHitDto
import dev.kobbler.app.data.WallItem
import kotlin.test.Test
import kotlin.test.assertEquals

class SearchWallTest {

    private fun hit(type: String, title: String, year: Int? = null, kind: String? = null, authors: List<String>? = null) =
        WallItem.Library(SearchHitDto(type = type, id = title, title = title, year = year, kind = kind, authors = authors))

    private fun item(title: String, type: String = "movie", year: Int? = null, id: String = title, poster: String = "", authors: List<String> = emptyList()) = DiscoverItem(
        provider = if (type == "book") "hardcover" else "tmdb", providerId = id, mediaType = type, title = title, year = year,
        description = null, posterUrl = poster, backdropUrl = null, genres = emptyList(),
        rating = null, ratingCount = null, authors = authors, libraryId = null,
        wantStatus = null, isInLibrary = false,
    )

    private fun titles(vararg items: DiscoverItem) = LateResults.Titles(SearchSource.Videos, items.toList())

    private fun SearchWall.lateTitles() = late.filterIsInstance<LateResults.Titles>().flatMap { it.items }.map { it.title }

    @Test
    fun `late titles already on the wall are left out`() {
        val wall = listOf(
            hit("movie", "Dune", 2021),
            hit("tv_show", "Dune: Prophecy", 2024),
            hit("book", "Dune", authors = listOf("Frank Herbert")),
            WallItem.Known(item("Dune: Part Two", id = "2")),
        )
        val late = titles(
            item("DUNE", year = 2021), item("Dune", year = 1984), item("Dune - Prophecy", "tv", 2024),
            item("Dune: Part Two (renamed)", id = "2"), item("Dune", "book", authors = listOf("Frank Herbert")),
            item("Dune Drifter", id = "9"), item("Dune Drifter", id = "9"),
        )
        val shown = searchWall(wall, listOf(late), SearchScope.All)
        assertEquals(wall.map { it.focusKey }, shown.titles.map { it.focusKey })
        assertEquals(listOf("Dune", "Dune Drifter"), shown.lateTitles())
    }

    @Test
    fun `a late title lends its poster to the one on the wall without one`() {
        val wall = listOf(WallItem.Known(item("Rare", id = "1")), WallItem.Known(item("Known", id = "2", poster = "own.jpg")))
        val shown = searchWall(wall, listOf(titles(item("Rare", id = "1", poster = "late.jpg"), item("Known", id = "2", poster = "late.jpg"))), SearchScope.All)
        assertEquals(listOf("late.jpg", "own.jpg"), shown.titles.map { (it as WallItem.Known).item.posterUrl })
    }

    @Test
    fun `each scope keeps its own, wherever it was found`() {
        val wall = listOf(
            hit("movie", "Film"), hit("tv_show", "Show", kind = "tv"), hit("tv_show", "League", kind = "sport"), hit("book", "Book"),
            hit("author", "Author"), hit("person", "Person"), hit("tv_episode", "Episode"), hit("setting", "Setting"),
            WallItem.Known(item("Far Show", "tv")),
        )
        val late = listOf(titles(item("Late Film"), item("Late Show", "tv")), LateResults.Iptv(listOf(IptvChannel(id = "i", name = "Channel", iconUrl = null, category = null, language = null, country = null))))
        fun read(scope: SearchScope) = searchWall(wall, late, scope).let { shown ->
            shown.titles.map { it.focusKey.substringAfterLast('.') } + shown.parts.map { it.id } + shown.lateTitles() + shown.late.filterIsInstance<LateResults.Iptv>().map { "iptv" }
        }
        assertEquals(listOf("Film", "Show", "League", "Book", "Author", "Person", "Far Show", "Episode", "Late Film", "Late Show", "iptv"), read(SearchScope.All))
        assertEquals(listOf("Film", "Person", "Late Film"), read(SearchScope.Movies))
        assertEquals(listOf("Show", "Person", "Far Show", "Episode", "Late Show"), read(SearchScope.Tv))
        assertEquals(listOf("League"), read(SearchScope.Sports))
        assertEquals(listOf("Book", "Author"), read(SearchScope.Books))
        assertEquals(listOf("iptv"), read(SearchScope.Iptv))
        assertEquals(emptyList(), read(SearchScope.LiveTv))
    }

    @Test
    fun `a show on the wall stands for its own seasons and episodes`() {
        fun part(id: String, show: String) = WallItem.Library(SearchHitDto(type = "tv_episode", id = id, showId = show))
        val wall = listOf(hit("tv_show", "s1"), part("e1", "s1"), part("e2", "s2"))
        assertEquals(listOf("e2"), searchWall(wall, emptyList(), SearchScope.All).parts.map { it.id })
    }

    @Test
    fun `a search asks only the sources its scope and sections can show`() {
        val all = SearchScope.entries
        val wall = SearchSource.Wall
        val guides = setOf(SearchSource.Live, SearchSource.Iptv)
        assertEquals(SearchSource.entries.toSet(), searchSources(SearchScope.All, all, narrowed = false))
        assertEquals(setOf(wall, SearchSource.Videos), searchSources(SearchScope.All, all, narrowed = true))
        assertEquals(setOf(wall, SearchSource.Videos) + guides, searchSources(SearchScope.Movies, all, narrowed = false))
        assertEquals(setOf(wall, SearchSource.Books) + guides, searchSources(SearchScope.Books, all, narrowed = false))
        assertEquals(setOf(wall, SearchSource.Books), searchSources(SearchScope.All, listOf(SearchScope.All, SearchScope.Books), narrowed = false))
    }
}
