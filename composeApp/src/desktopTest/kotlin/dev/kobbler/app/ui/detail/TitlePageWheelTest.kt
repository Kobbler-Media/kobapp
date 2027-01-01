package dev.kobbler.app.ui.detail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performMouseInput
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.detail.tvshow.SHOW_PATH
import dev.kobbler.app.ui.detail.tvshow.detailPage
import dev.kobbler.app.ui.detail.tvshow.focusedText
import dev.kobbler.app.ui.detail.tvshow.press
import dev.kobbler.app.ui.navigation.Destination
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals

/** A wheel turned anywhere on a page moves it, with nothing pressed first. */
@OptIn(ExperimentalTestApi::class)
class TitlePageWheelTest {

    private val words = "A long stretch of words about it that goes on for a good while. ".repeat(6)
    private val cast = (1..12).joinToString(",", "\"cast\":[", "]") { """{"person_id":"p$it","person_name":"Person $it","character_name":"Role $it"}""" }
    private val found = (1..12).joinToString(",", "\"cast\":[", "]") { """{"name":"Person $it","character":"Role $it","external_id":"$it"}""" }
    private val extras = (1..12).joinToString(",", "{\"related\":[", "]}") { """{"provider":"tmdb","provider_id":"5$it","media_type":"movie","title":"Like $it","year":1998}""" }
    private fun episodes(n: Int, more: (Int) -> String) = (1..n).joinToString(",") { """{"title":"Episode $it","description":"$words",${more(it)}}""" }

    private val routes: Map<String, (HttpExchange) -> String> = mapOf(
        "/api/v1/admin/movies/m1" to """{"id":"m1","title":"Title","year":1995,"description":"$words","is_in_library":true,"file_path":"/a.mkv","identifiers":{"tmdb_id":"949"},$cast}""",
        SHOW_PATH to """{"id":"show-1","title":"Title","year":2015,"description":"$words","identifiers":{"tmdb_id":"77"},$cast,"seasons":[{"id":"season-1","season_identifier":"1","season_sort_order":1,"episodes":[${episodes(20) { """"id":"e$it","episode_identifier":"$it","episode_sort_order":$it,"runtime":45,"is_in_library":true""" }}]}]}""",
        "/api/v1/admin/movies/m2" to """{"id":"m2","title":"Title","year":1995,"description":"$words","identifiers":{"tmdb_id":"949"},$cast}""",
        "/api/v1/admin/tv/shows/show-2" to """{"id":"show-2","title":"Title","year":2015,"description":"$words","identifiers":{"tmdb_id":"77"},$cast,"seasons":[{"id":"season-1","season_identifier":"1","season_sort_order":1,"episodes":[${episodes(20) { """"id":"e$it","episode_identifier":"$it","episode_sort_order":$it,"runtime":45""" }}]}],"continue_episode":{"season_idx":0,"episode_idx":0,"episode_id":"e1","position_seconds":0}}""",
        "/api/v1/library/books/b1" to """{"id":"b1","title":"Title","authors":[{"id":"a1","name":"Author"}],"description":"${words.repeat(3)}","is_in_library":true,"formats":["epub"]}""",
        "/api/v1/library/books/b1/recommendations" to (1..12).joinToString(",", "[", "]") { """{"id":"bb$it","title":"Like $it","authors":["Author"],"reason":"same_author"}""" },
        "/api/v1/admin/discover/movie/tmdb/949" to """{"media_type":"movie","provider":"tmdb","details":{"title":"Title","year":1995,"description":"$words","identifiers":{"tmdb_id":"949"},$found}}""",
        "/api/v1/admin/discover/tv/tmdb/77" to """{"media_type":"tv","provider":"tmdb","details":{"title":"Title","year":1995,"description":"$words","identifiers":{"tmdb_id":"77"},$found,"seasons":[{"season_number":1,"title":"Season 1","episode_count":20}]}}""",
        "/api/v1/admin/discover/tv/tmdb/77/season/1" to """{"episodes":[${episodes(20) { "\"episode_number\":$it" }}]}""",
        "/api/v1/admin/discover/movie/tmdb/949/extras" to extras,
        "/api/v1/admin/discover/tv/tmdb/77/extras" to extras,
    ).mapValues { (_, body) -> { _: HttpExchange -> body } }

    private class Page(val destination: Destination, val last: String)

    private val pages = listOf(
        Page(Destination.TvShowDetail("show-1"), "Episode 1"),
        Page(Destination.MovieDetail("m1"), "Like 1"),
        Page(Destination.BookDetail("b1"), "Like 1"),
        Page(Destination.DiscoverItemDetail("movie", "tmdb", "949"), "Like 1"),
        Page(Destination.DiscoverItemDetail("tv", "tmdb", "77"), "Episode 1"),
    )

    private val streamed = listOf(
        Page(Destination.TvShowDetail("show-2"), "Episode 1"),
        Page(Destination.MovieDetail("m2"), "Like 1"),
        Page(Destination.DiscoverItemDetail("movie", "tmdb", "949"), "Like 1"),
        Page(Destination.DiscoverItemDetail("tv", "tmdb", "77"), "Episode 1"),
    )

    private fun DesktopComposeUiTest.scrolled(): Float =
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).fetchSemanticsNodes()
            .maxOfOrNull { it.config[SemanticsProperties.VerticalScrollAxisRange].value() } ?: error("nothing scrolls")

    private fun DesktopComposeUiTest.wheel(at: Offset, notches: Int) {
        onAllNodes(isRoot()).onFirst().performMouseInput {
            moveTo(at)
            repeat(abs(notches)) { scroll(if (notches > 0) 1f else -1f); advanceEventTime(30) }
        }
        mainClock.advanceTimeBy(600)
        waitForIdle()
    }

    private fun DesktopComposeUiTest.open(page: Page) {
        waitUntil("${page.destination}", UiTimeoutMs) { onAllNodesWithText(page.last, substring = true).fetchSemanticsNodes().isNotEmpty() }
        mainClock.advanceTimeBy(1_500)
        waitForIdle()
    }

    private val over = mapOf(
        "the rail" to Offset(30f, 300f), "the way back" to Offset(118f, 26f), "the search" to Offset(300f, 26f), "the account" to Offset(1400f, 26f),
        "the picture" to Offset(1000f, 200f), "the title" to Offset(120f, 180f), "a button" to Offset(150f, 420f), "the gap above the tabs" to Offset(700f, 480f),
        "the lower left" to Offset(200f, 600f), "the lower right" to Offset(1380f, 600f), "the foot" to Offset(700f, 690f),
    )

    @Test
    fun `the wheel scrolls a page from its top wherever the pointer is`() {
        val dead = mutableListOf<String>()
        for (page in pages) detailPage(page.destination, routes, canStream = true, formFactor = FormFactor.Desktop, width = 1440, height = 700) {
            open(page)
            for ((name, at) in over) {
                wheel(at, 3)
                if (scrolled() <= 0f) dead += "${page.destination}: $name"
                wheel(over.getValue("the foot"), -12)
                assertEquals(0f, scrolled(), "${page.destination}: back to the top after $name")
            }
        }
        assertEquals(emptyList(), dead.toList(), dead.joinToString("\n"))
    }

    @Test
    fun `streams found, or not, after the page was scrolled leave it there, and a key goes to what has focus`() {
        val moved = mutableListOf<String>()
        val options = """{"options":[{"id":"o1","release_title":"Release.1080p","debrid_provider":"rd","debrid_provider_id":"rd1"}]}"""
        for (page in streamed) for (answer in listOf(options, """{"options":[],"errors":[]}""")) {
            val found = CountDownLatch(1)
            val search = "/api/v1/admin/stream/search" to { _: HttpExchange -> found.await(60, TimeUnit.SECONDS); answer }
            detailPage(page.destination, routes + search, canStream = true, formFactor = FormFactor.Desktop, width = 1440, height = 700) {
                open(page)
                assertEquals("Finding streams…", focusedText())
                wheel(over.getValue("the foot"), 24)
                val left = scrolled()
                found.countDown()
                waitUntil("an answer", UiTimeoutMs) { focusedText()?.let { it.startsWith("Stream") || it == "No streams yet" } == true }
                mainClock.advanceTimeBy(1_500)
                waitForIdle()
                if (left < 400f || scrolled() != left) moved += "${page.destination}: $left to ${scrolled()}"
                press(Key.DirectionRight)
                mainClock.advanceTimeBy(1_500)
                waitForIdle()
                if (scrolled() >= left) moved += "${page.destination}: ${focusedText()} took focus out of sight"
            }
        }
        assertEquals(emptyList(), moved.toList(), moved.joinToString("\n"))
    }
}
