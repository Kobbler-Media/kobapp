package dev.kobbler.app.ui.detail

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.unit.dp
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.ui.detail.tvshow.SHOW_PATH
import dev.kobbler.app.ui.detail.tvshow.assertFocusSettlesOn
import dev.kobbler.app.ui.detail.tvshow.detailPage
import dev.kobbler.app.ui.detail.tvshow.focusedText
import dev.kobbler.app.ui.detail.tvshow.moveUntil
import dev.kobbler.app.ui.detail.tvshow.press
import dev.kobbler.app.ui.detail.tvshow.showJson
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.navigation.NavigationState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What a remote finds on every title page, with the page and what hangs off it answering late. */
@OptIn(ExperimentalTestApi::class)
class TitlePageFocusTest {

    private val words = "A long stretch of words about it that goes on for a good while. ".repeat(12)
    private val extras = """{"related":[{"provider":"tmdb","provider_id":"5","media_type":"movie","title":"Ronin","year":1998}],
        "trailer":{"youtube_id":"abc","name":"Official trailer"},"scores":{"imdb":8.3}}"""
    private val cast = """"cast":[{"person_id":"p1","person_name":"Al Pacino","character_name":"Hanna"},{"person_id":"p2","person_name":"Amy Brenneman","character_name":"Eady"}]"""
    private val found = """"title":"Found","year":1995,"description":"$words","identifiers":{"tmdb_id":"949"},"cast":[{"name":"Jon Voight","character":"Nate","external_id":"10127"}]"""
    private val films = """[{"provider_id":"7","media_type":"movie","title":"Anaconda","year":1997,"credit_type":"cast"},
        {"provider_id":"8","media_type":"movie","title":"Runaway Train","year":1985,"credit_type":"cast","in_library":true,"library_id":"m8"}]"""
    private val held = showJson().replaceFirst("{", """{"description":"$words","identifiers":{"tmdb_id":"77"},$cast,""")

    private fun film(id: String, held: Boolean) =
        """{"id":"$id","title":"Heat","year":1995,"description":"$words","is_in_library":$held,"file_path":${if (held) "\"/heat.mkv\"" else "null"},"identifiers":{"tmdb_id":"949"},$cast}"""

    private fun book(id: String, more: String) =
        """{"id":"$id","title":"Thud!","authors":[{"id":"a1","name":"Terry Pratchett"}],"description":"$words","is_in_library":true,$more}"""

    private val pages: Map<String, String> = mapOf(
        "/api/v1/admin/movies/held" to film("held", true),
        "/api/v1/admin/movies/streamed" to film("streamed", false),
        SHOW_PATH to held,
        "/api/v1/admin/tv/episodes/e1-3" to """{"id":"e1-3","season_id":"season-1","episode_identifier":"3","episode_sort_order":3}""",
        "/api/v1/admin/tv/episodes/e3-1" to """{"id":"e3-1","season_id":"season-3","episode_identifier":"1","episode_sort_order":1}""",
        "/api/v1/admin/tv/seasons/season-3" to """{"id":"season-3","show_id":"show-1","season_identifier":"3","season_sort_order":3}""",
        "/api/v1/admin/tv/seasons/season-1" to """{"id":"season-1","show_id":"show-1","season_identifier":"1","season_sort_order":1}""",
        "/api/v1/library/books/read" to book("read", """"formats":["epub"]"""),
        "/api/v1/library/books/heard" to book("heard", """"formats":[],"has_audiobook":true"""),
        "/api/v1/admin/people/p1" to """{"id":"p1","name":"Al Pacino","bio":"$words"}""",
        "/api/v1/admin/people/p1/filmography" to """{"credits":$films}""",
        "/api/v1/admin/discover/person/tmdb/10127" to """{"name":"Jon Voight","credits":$films}""",
        "/api/v1/admin/discover/movie/tmdb/949" to """{"media_type":"movie","provider":"tmdb","details":{$found}}""",
        "/api/v1/admin/discover/tv/tmdb/77" to """{"media_type":"tv","provider":"tmdb","details":{$found,"seasons":[{"season_number":1,"title":"Season 1","episode_count":2},{"season_number":2,"title":"Season 2","episode_count":2}]}}""",
        "/api/v1/admin/discover/book/hardcover/42" to """{"media_type":"book","provider":"hardcover","details":{"title":"Found","authors":["Ursula K. Le Guin"],"description":"$words"}}""",
    )

    private val hangers: Map<String, String> = mapOf(
        "/api/v1/admin/discover/movie/tmdb/949/extras" to extras,
        "/api/v1/admin/discover/tv/tmdb/949/extras" to extras,
        "/api/v1/admin/discover/tv/tmdb/77/extras" to extras,
        "/api/v1/admin/discover/tv/tmdb/77/season/1" to """{"episodes":[{"episode_number":1,"title":"One","description":"$words"},{"episode_number":2,"title":"Two"}]}""",
        "/api/v1/admin/stream/search" to """{"options":[{"id":"o1","release_title":"The.Release.1080p","debrid_provider":"rd","debrid_provider_id":"rd1"}]}""",
        "/api/v1/library/shelves" to """{"items":[{"id":"s1","name":"Holiday"}]}""",
        "/api/v1/admin/books/read/reading" to """{"status":null}""",
    )

    private val routes: Map<String, (HttpExchange) -> String> =
        pages.mapValues { (_, body) -> { _: HttpExchange -> Thread.sleep(150); body } } +
            hangers.mapValues { (_, body) -> { _: HttpExchange -> Thread.sleep(400); body } }

    private class Page(val name: String, val destination: Destination, val title: String, val late: String, val lead: (String) -> Boolean)

    private fun starts(vararg labels: String): (String) -> Boolean = { at -> labels.any(at::startsWith) }

    private val table = listOf(
        Page("a film on disk", Destination.MovieDetail("held"), "Heat", "8.3", starts("Play")),
        Page("a film to stream", Destination.MovieDetail("streamed"), "Heat", "8.3", starts("Stream")),
        Page("a show", Destination.TvShowDetail("show-1"), "Remote Show", "8.3", starts("Resume")),
        Page("a season", Destination.TvShowDetail("show-1", seasonId = "season-2"), "Remote Show", "8.3", starts("Resume")),
        Page("an episode", Destination.EpisodeDetail("e1-3"), "Remote Show", "S1E3 title", starts("Play", "Watch again")),
        Page("a book", Destination.BookDetail("read"), "Thud!", "Add to shelf", starts("Read")),
        Page("an audiobook", Destination.BookDetail("heard"), "Thud!", "Add to shelf", starts("Listen")),
        Page("a person", Destination.PersonDetail("p1"), "Al Pacino", "Anaconda", starts("By year")),
        Page("a person from Discover", Destination.DiscoverPerson("10127"), "Jon Voight", "Anaconda", starts("By year")),
        Page("a film from Discover", Destination.DiscoverItemDetail("movie", "tmdb", "949"), "Found", "8.3", starts("Stream")),
        Page("a show from Discover", Destination.DiscoverItemDetail("tv", "tmdb", "77"), "Found", "One", starts("Stream")),
        Page("a book from Discover", Destination.DiscoverItemDetail("book", "hardcover", "42"), "Found", "Want", starts("Want")),
    )

    private val railWidth = 72f

    private fun open(page: Page, nav: NavigationState = NavigationState(), test: DesktopComposeUiTest.() -> Unit) =
        detailPage(page.destination, routes, canStream = true, nav = nav) {
            waitUntil("${page.name}: ${page.late}", UiTimeoutMs) { rowHas(page.late) || onAllNodesWithText(page.late, substring = true).fetchSemanticsNodes().isNotEmpty() }
            waitUntil("${page.name}: the lead has focus, not ${focusedText()}", UiTimeoutMs) { focusedText()?.let(page.lead) == true }
            test()
        }

    private fun DesktopComposeUiTest.assertTopInView(name: String) {
        val title = table.first { it.name == name }.title
        val top = onAllNodesWithText(title).onFirst().getUnclippedBoundsInRoot().top
        assertTrue(top >= 0.dp && top < 400.dp, "$name: the title is at $top")
    }

    @Test
    fun `every page opens on its lead with its top in view, however late the rest arrives`() {
        for (page in table) open(page) {
            mainClock.advanceTimeBy(1_500)
            waitForIdle()
            assertTrue(focusedText()?.let(page.lead) == true, "${page.name}: focus went to ${focusedText()}")
            assertTopInView(page.name)
        }
    }

    @Test
    fun `a remote comes to every control on every page and gets back to the top`() {
        val faults = mutableListOf<String>()
        for (page in table) open(page) {
            val walk = walkWithRemote(from = railWidth)
            // A person's film stands beside their words, higher up the page.
            val jumps = walk.jumps.filterNot { it.startsWith("Show more") }
            if (jumps.isNotEmpty()) faults += "${page.name}: off the end of a row, $jumps"
            if (walk.missed.isNotEmpty()) faults += "${page.name}: never came to ${walk.missed}, only ${walk.reached}"
            runCatching { assertTopInView(page.name) }.onFailure { faults += "${it.message}, at ${walk.endedAt}" }
        }
        assertEquals(emptyList(), faults.toList(), faults.joinToString("\n"))
    }

    private class Opener(val page: String, val control: String, val along: List<Key>, val option: String? = null)

    private val right = List(6) { Key.DirectionRight }
    private val openers = listOf(
        Opener("a film on disk", "More", right),
        Opener("a film on disk", "More", right, "Rate"),
        Opener("a film to stream", ChooseStreamLabel, right),
        Opener("a show", "More", right, "Want"),
        Opener("a book", "Add to shelf", right),
        Opener("a film from Discover", "More", right, "Rate"),
        Opener("a show from Discover", "Want", right),
        Opener("a show from Discover", "More", right, "Rate"),
    )

    @Test
    fun `whatever a button opens gives focus back to it`() {
        for (opener in openers) open(table.first { it.name == opener.page }) {
            val name = "${opener.page}, ${opener.control} ${opener.option.orEmpty()}"
            moveUntil(Key.DirectionRight, { it == opener.control }, maxSteps = opener.along.size)
            assertEquals(opener.control, focusedText(), name)
            press(Key.Enter)
            waitUntil("$name opens", UiTimeoutMs) { focusedText() != opener.control && focusedText() != null }
            if (opener.option != null) {
                moveUntil(Key.DirectionDown, { it == opener.option }, maxSteps = 14)
                assertEquals(opener.option, focusedText(), name)
                press(Key.Enter)
                waitUntil("$name opens its own", UiTimeoutMs) { focusedText() != opener.option && focusedText() != null }
            }
            press(Key.Back)
            assertFocusSettlesOn(opener.control)
        }
    }

    @Test
    fun `an episode's page gives focus back to the words that opened it`() {
        val nav = NavigationState()
        open(table.first { it.name == "a show" }, nav) {
            press(Key.DirectionDown)
            press(Key.DirectionDown)
            press(Key.DirectionRight)
            val words = focusedText()
            assertTrue(words?.contains("S3E1 title") == true, "on $words")
            press(Key.Enter)
            waitUntil("the episode's page", UiTimeoutMs) { nav.current is Destination.EpisodeDetail && focusedText()?.startsWith("Play") == true }
            runOnIdle { nav.goBack() }
            assertFocusSettlesOn(words!!)
        }
    }
}
