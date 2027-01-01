package dev.kobbler.app.ui.dashboard.home

import dev.kobbler.app.data.HomeData
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.MediaType
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.UpcomingItem
import dev.kobbler.app.data.defaultMenu
import dev.kobbler.app.data.toUpNextItem
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate

class HomeRowTest {

    private val film = """{"media_type":"movie","media_id":"m1","title":"Film","link":"/movies/m1","progress_percent":40}"""
    private val book = """{"media_type":"book","media_id":"b1","title":"Novel","link":"/library/books/b1","progress_percent":20}"""
    private val arrivals =
        """[{"item_type":"movie","id":"r1","title":"New film","subtitle":"2026","link":"/movies/r1"},{"item_type":"book","id":"b2","title":"New book","subtitle":"A","link":"/library/books/b2"},{"item_type":"event","id":"e1","title":"Final","subtitle":"League","link":"/sports/l1"}]"""
    private val shelves =
        """"next_in_series":[{"media_type":"book","id":"b3","title":"Third","series_name":"Saga","series_index":3.0}],"recent_ebooks":[{"id":"b2","title":"New book","authors":"A"}],"recent_audiobooks":[{"id":"b4","title":"Heard","authors":"B"}],"recent_sports":[{"show_id":"l1","show_title":"League","season_identifier":"2026","episode_id":"e1","episode_identifier":"1","episode_title":"Final"}]"""

    private val live = listOf(HomeRow.Live("live-tv", "Live TV for you", emptyList()))

    private fun home(json: String): HomeData = runBlocking {
        StubServer(mapOf("/api/v1/admin/discover" to { _ -> json })).use { KobblerApi(HttpClient(), it.url, "token").getDiscover() }
    }

    private fun lead(data: HomeData, menu: List<MenuEntry>) = homeLead(
        UpNextQueue(data.watchNext.map { it.toUpNextItem() }) {},
        UpNextQueue(data.readNext.map { it.toUpNextItem() }) {},
        menu,
    )

    private fun rows(data: HomeData, menu: List<MenuEntry>) = homeRows(data, lead(data, menu), UpcomingQueue(data.upcoming) {}, live, menu).map { it.key }

    private val withoutFilms = home("""{"watch_next":[$film],"read_next":[$book],"recently_added":$arrivals,"sections":[],$shelves}""")

    @Test
    fun `each section brings its rows where the menu puts it`() {
        val reading = listOf("series", "audiobooks", "books")
        val cases = listOf(
            defaultMenu(isKids = false) to listOf("sports", "live-tv", "continue") + reading,
            listOf("books", "sports", "movies", "livetv").map { MenuEntry(it) } to reading + "sports" + "continue" + "live-tv",
        )
        for ((menu, expected) in cases) assertEquals(expected, rows(withoutFilms, menu))
    }

    @Test
    fun `the hero is about whichever comes first in the menu, or the only one there is`() {
        val booksFirst = listOf("books", "movies").map { MenuEntry(it) }
        val booksOnly = home("""{"watch_next":[],"read_next":[$book],"recently_added":[],"sections":[],$shelves}""")
        assertEquals("Up next", continueTitle(lead(withoutFilms, defaultMenu(isKids = false)).lead.items))
        assertEquals("Keep reading", continueTitle(lead(withoutFilms, booksFirst).lead.items))
        assertEquals("Keep reading", continueTitle(lead(booksOnly, defaultMenu(isKids = false)).lead.items))
    }

    // The same rows in the same order, in the same words, as homeRows and comingUpAfter in kobbler/web/src/lib.
    @Test
    fun `rows and their titles follow the web page's`() {
        val pick = """{"provider":"tmdb","provider_id":"1","media_type":"movie","title":"Pick"}"""
        val data = home(
            """{"watch_next":[$film],"read_next":[$book],"recently_added":$arrivals,""" +
                """"stremio_continue":[{"provider":"tmdb","provider_id":"2","media_type":"tv","title":"Started","identifiers":{"tmdb_id":"2"}}],""" +
                """"for_you":[{"provider":"tmdb","provider_id":"3","media_type":"movie","title":"Chosen","because":["Film"]}],""" +
                """"sections":[{"title":"New releases","section_key":"new","sort_order":2,"items":[$pick]},{"title":"Popular films","section_key":"popular","sort_order":1,"items":[$pick]}]}""",
        ).copy(upcoming = listOf(UpcomingItem("u1", MediaType.TvShow, "Next", null, null, null, LocalDate(2027, 1, 2), "/tv/episodes/u1")))
        val menu = defaultMenu(isKids = false)
        val lead = lead(data, menu)
        val titles = homeRows(data, lead, UpcomingQueue(data.upcoming) {}, live, menu).map { it.title }
        assertEquals("Up next", continueTitle(lead.lead.items))
        assertEquals(
            listOf(
                "Recently added to your library", "Coming up", "Continue watching from Stremio", "For you",
                "Popular films", "New releases", "Live TV for you", "Keep reading",
            ),
            titles,
        )
    }

    @Test
    fun `arrivals stay one mixed row, unless each kind has a row of its own`() {
        val films = home("""{"watch_next":[$film],"recently_added":$arrivals,"sections":[]}""")
        assertEquals(listOf("New film", "New book", "Final"), films.recentlyAdded.map { it.title })
        assertEquals(listOf("recent", "live-tv"), rows(films, defaultMenu(isKids = false)))
        assertEquals(emptyList(), withoutFilms.recentlyAdded)
    }

    @Test
    fun `a series card says which book it is`() {
        assertEquals("Saga, book 3", withoutFilms.shelves.first { it.key == "series" }.items.single().subtitle)
    }

    @Test
    fun `an empty home asks for what the sections need`() {
        fun steps(vararg ids: String) = firstSteps(ids.map { MenuEntry(it) }).substringBefore(" on kobbler")
        assertEquals("Add a media folder", steps("books"))
        assertEquals("Connect a tuner or add an IPTV source", steps("livetv", "iptv"))
        assertEquals("Every section is hidden. Turn some back on in Settings, under Your menu.", firstSteps(emptyList()))
    }
}
