package dev.kobbler.app.ui.detail

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.detail.tvshow.SHOW_PATH
import dev.kobbler.app.ui.detail.tvshow.StillTag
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

@OptIn(ExperimentalTestApi::class)
class TitleExtrasTest {

    private fun item(id: Int, type: String, title: String, year: Int) =
        """{"provider":"tmdb","provider_id":"$id","media_type":"$type","title":"$title","year":$year,"release_date":"$year-05-01"}"""

    private val extras = """{"related":[${item(5, "movie", "Ronin", 1998)}],
        "collection":{"name":"Heat Collection","items":[${item(6, "movie", "Heat 2", 2027)}]},
        "trailer":{"youtube_id":"abc","name":"Official trailer"},"scores":{"imdb":8.3,"rotten_tomatoes":84}}"""

    private val person = """{"name":"Jon Voight","credits":[
        {"provider_id":"7","media_type":"movie","title":"Anaconda","year":1997,"credit_type":"cast"},
        {"provider_id":"8","media_type":"movie","title":"Runaway Train","year":1985,"credit_type":"cast","in_library":true,"library_id":"m8"}]}"""

    private val routes = mapOf<String, (HttpExchange) -> String>(
        "/api/v1/admin/movies/m1" to { _ -> """{"id":"m1","title":"Heat","year":1995,"is_in_library":true,"identifiers":{"tmdb_id":"949"},
            "cast":[{"person_id":"p1","person_name":"Al Pacino","character_name":"Hanna"}]}""" },
        "/api/v1/admin/discover/movie/tmdb/949" to { _ -> """{"media_type":"movie","provider":"tmdb","details":{"title":"Heat","year":1995,
            "identifiers":{"tmdb_id":"949"},"cast":[{"name":"Jon Voight","character":"Nate","external_id":"10127"}]}}""" },
        "/api/v1/admin/discover/movie/tmdb/949/extras" to { _ -> extras },
        "/api/v1/admin/discover/tv/tmdb/77/extras" to { _ -> extras },
        "/api/v1/admin/discover/person/tmdb/10127" to { _ -> person },
        "/api/v1/admin/people/p1" to { _ -> """{"id":"p1","name":"Al Pacino"}""" },
        "/api/v1/admin/people/p1/filmography" to { _ -> """{"credits":[]}""" },
        "/api/v1/admin/tv/episodes/e1-3" to { _ -> """{"id":"e1-3","season_id":"season-1","episode_identifier":"3","episode_sort_order":3}""" },
        "/api/v1/admin/tv/seasons/season-1" to { _ -> """{"id":"season-1","show_id":"show-1","season_identifier":"1","season_sort_order":1}""" },
        SHOW_PATH to { _ ->
            showJson().replaceFirst("{", """{"identifiers":{"tmdb_id":"77"},"status":"ended","cast":[{"person_id":"p1","person_name":"Al Pacino","character_name":"Hanna"}],""")
        },
    )

    private fun DesktopComposeUiTest.shown(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun DesktopComposeUiTest.await(text: String) = waitUntil(text, UiTimeoutMs) { shown(text) }
    private fun DesktopComposeUiTest.open(text: String) {
        await(text)
        onAllNodesWithText(text).onFirst().performScrollTo().performClick()
        waitForIdle()
    }

    private fun page(destination: Destination, formFactor: FormFactor, test: DesktopComposeUiTest.(NavigationState) -> Unit) {
        val nav = NavigationState()
        val phone = formFactor == FormFactor.Phone
        detailPage(destination, routes, nav = nav, formFactor = formFactor, width = if (phone) 412 else 1280, height = 1600) { test(nav) }
    }

    private val found = Destination.DiscoverItemDetail("movie", "tmdb", "949")

    @Test
    fun `a film shows its series, what is like it, its scores and a trailer, in the library or not`() {
        for (formFactor in FormFactor.entries) for (destination in listOf(Destination.MovieDetail("m1"), found)) page(destination, formFactor) {
            for (text in listOf("Heat Collection", "Heat 2", "More like this", "Ronin", "8.3", "84%")) await(text)
            for (source in listOf("IMDb", "Rotten Tomatoes")) assertTrue(rowHas(source), "$formFactor $destination: $source is not named")
            assertTrue(rowHas("Trailer") || openOverflowIfAny() && rowHas("Trailer"), "$formFactor $destination: no trailer")
        }
    }

    @Test
    fun `a title beside this one opens its own page`() = page(Destination.MovieDetail("m1"), FormFactor.Desktop) { nav ->
        open("Ronin")
        assertEquals(Destination.DiscoverItemDetail("movie", "tmdb", "5"), nav.current)
    }

    @Test
    fun `anyone in a film has a page, and it leads to all they have done`() {
        for (formFactor in FormFactor.entries) page(found, formFactor) { nav ->
            open("Jon Voight")
            assertEquals<Destination>(Destination.DiscoverPerson("10127"), nav.current)
            open("Anaconda")
            assertEquals<Destination>(Destination.DiscoverItemDetail("movie", "tmdb", "7"), nav.current)
            runOnIdle { nav.goBack() }
            open("Runaway Train")
            assertEquals<Destination>(Destination.MovieDetail("m8"), nav.current)
        }
    }

    @Test
    fun `a show's cast is a tab away, and still there on the way back`() {
        for (formFactor in FormFactor.entries) page(Destination.TvShowDetail("show-1"), formFactor) { nav ->
            await("Overview")
            assertTrue(!shown("Al Pacino"), "$formFactor: the cast is not under the episodes")
            open("Overview")
            for (text in listOf("Al Pacino", "Status")) await(text)
            assertTrue(!shown("S3E1 title"), "$formFactor: the episodes make way")
            open("Al Pacino")
            assertEquals<Destination>(Destination.PersonDetail("p1"), nav.current)
            runOnIdle { nav.goBack() }
            await("Hanna")
            open("Episodes")
            onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("S3E1 title", substring = true))
        }
    }

    @Test
    fun `an episode shows what is like its show`() = page(Destination.EpisodeDetail("e1-3"), FormFactor.Desktop) {
        for (text in listOf("More like this", "Ronin")) await(text)
    }

    @Test
    fun `everything on a show's page starts on one line`() {
        for (formFactor in FormFactor.entries) page(Destination.TvShowDetail("show-1"), formFactor) {
            await("More like this")
            // A narrow strip opens scrolled to the season in hand, which is not the first.
            onNodeWithText("Season 1").performScrollTo()
            waitForIdle()
            val season = onNodeWithText("Season 1").getUnclippedBoundsInRoot().left
            val rail = onNodeWithText("More like this").getUnclippedBoundsInRoot().left
            val still = onAllNodesWithTag(StillTag, useUnmergedTree = true).onFirst().getUnclippedBoundsInRoot().left
            assertEquals(rail, still, "$formFactor: the pictures")
            assertEquals(rail, season, "$formFactor: the seasons")
        }
    }

    @Test
    fun `a remote reaches the seasons in one press and the cast in a few`() = page(Destination.TvShowDetail("show-1"), FormFactor.TV) {
        await("Overview")
        press(Key.DirectionDown)
        assertEquals("Season 3", focusedText())
        press(Key.DirectionUp)
        assertEquals("Episodes", focusedText())
        press(Key.DirectionRight)
        assertEquals("Overview", focusedText())
        moveUntil(Key.DirectionDown, { it?.contains("Al Pacino") == true }, maxSteps = 1)
        assertTrue(focusedText()?.contains("Al Pacino") == true, "down from Overview landed on ${focusedText()}")
    }
}
