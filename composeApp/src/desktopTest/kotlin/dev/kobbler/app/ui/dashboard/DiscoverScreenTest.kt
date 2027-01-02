package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.navigation.DesktopScaffold
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.navigation.MobileScaffold
import dev.kobbler.app.ui.navigation.NavigationState
import dev.kobbler.app.ui.navigation.defaultNavConfig
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobfocus.LocalFocusScopeStore
import io.ktor.client.HttpClient
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DiscoverScreenTest {

    private val asked = CopyOnWriteArrayList<String>()

    private fun title(name: String) = """{"provider":"tmdb","provider_id":"${name.hashCode()}","media_type":"movie","title":"$name"}"""

    private fun rows(vararg names: String) = names.withIndex().joinToString(",", """{"rows":[""", """],"for_you":[]}""") { (i, name) ->
        """{"title":"$name","section_key":"k$i","sort_order":$i,"see_all":{"list":"popular","params":{"type":"movie"}},"items":[${title("Film in $name")}]}"""
    }

    private fun HttpExchange.note() = requestURI.toString().also { asked += it }

    private var failing = false

    private val routes = mapOf<String, (HttpExchange) -> String>(
        "/api/v1/admin/discover" to { _ -> """{"watch_next":[],"recently_added":[],"sections":[]}""" },
        "/api/v1/admin/discover/new/filters" to { _ ->
            """{"genres":["Comedy","Horror"],"networks":[{"id":49,"name":"HBO"}],"studios":[{"id":3,"name":"Pixar"}],"hides_owned":true}"""
        },
        "/api/v1/admin/discover/browse" to { ex ->
            val url = ex.note()
            when {
                failing -> "not json"
                "genre=Horror" in url && "min_score=8" in url -> rows()
                "genre=Horror" in url -> rows("Popular Movies")
                else -> rows("Popular Movies", "Trending TV", "Upcoming")
            }
        },
        "/api/v1/admin/discover/rows" to { ex ->
            if (ex.requestMethod == "PUT") asked += "PUT " + ex.requestURI
            """{"rows":[]}"""
        },
        "/api/v1/admin/discover/popular" to { ex -> ex.note(); """{"items":[${title("Listed")}],"next_cursor":null}""" },
        WallPath to { ex -> ex.note(); wallOf("""{"type":"movie","id":"m1","title":"Horrible Film"}""") },
        "/api/v1/admin/search/suggestions" to { _ -> """{"suggestions":[]}""" },
        "/api/v1/admin/video-metadata/search/movies" to { ex -> ex.note(); """{"results":[]}""" },
        "/api/v1/admin/video-metadata/search/tv" to { ex -> ex.note(); """{"results":[]}""" },
        "/api/v1/admin/livetv/guide" to { ex -> ex.note(); """{"channels":[]}""" },
        "/api/v1/admin/iptv/channels" to { ex -> ex.note(); """{"items":[],"total":0}""" },
    )

    private fun DesktopComposeUiTest.shown(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun DesktopComposeUiTest.await(text: String) = waitUntil(text, UiTimeoutMs) { shown(text) }
    private fun DesktopComposeUiTest.awaitAsked(what: String, matches: (String) -> Boolean) = waitUntil("$what in $asked", UiTimeoutMs) { asked.any(matches) }

    private fun DesktopComposeUiTest.pick(chip: String, choice: String) {
        onAllNodesWithText(chip).onFirst().performClick()
        val option = hasText(choice) and (hasAnyAncestor(isDialog()) or hasAnyAncestor(isPopup()))
        waitUntil("$choice is offered", UiTimeoutMs) { onAllNodes(option).fetchSemanticsNodes().isNotEmpty() }
        onNode(option).performClick()
        waitForIdle()
    }

    private fun DesktopComposeUiTest.narrow(formFactor: FormFactor, chip: String, group: String, choice: String) {
        if (formFactor != FormFactor.Phone) return pick(chip, choice)
        onNodeWithText("Filters", substring = true).performClick()
        await("Show titles")
        onNode(hasText(group) and hasStateDescription("Shut")).performScrollTo().performClick()
        onNode(hasText(choice) and hasAnyAncestor(isDialog())).performScrollTo().performClick()
        onNodeWithText("Show titles").performClick()
        waitForIdle()
    }

    private fun app(formFactor: FormFactor, start: Destination = Destination.Tab.Discover, isAdmin: Boolean = false, test: DesktopComposeUiTest.(NavigationState) -> Unit) =
        runUiTest(width = if (formFactor == FormFactor.Phone) 420 else 1280, height = 1000) {
            DataCache.clear()
            asked.clear()
            failing = false
            StubServer(routes).use { stub ->
                val nav = NavigationState().apply { navigate(start) }
                val api = KobblerApi(HttpClient(), stub.url, "token", isAdmin = isAdmin)
                setContent {
                    val auth = AuthState(rememberCoroutineScope(), formFactor)
                    CompositionLocalProvider(LocalAuthState provides auth, LocalFocusScopeStore provides FocusScopeStore()) {
                        KobappTheme(formFactor = formFactor) {
                            if (formFactor == FormFactor.Phone) MobileScaffold(nav, defaultNavConfig, api, formFactor, null, GlobalPlayerState())
                            else DesktopScaffold(nav, defaultNavConfig, api, formFactor, null, GlobalPlayerState())
                        }
                    }
                }
                test(nav)
            }
        }

    @Test
    fun `every row is there with ways in by genre, network and studio`() {
        for (formFactor in FormFactor.entries) app(formFactor) { nav ->
            await("Popular Movies")
            val page = onAllNodes(hasScrollToIndexAction() and hasAnyDescendant(hasText("Popular Movies"))).onFirst()
            for (text in listOf("Genres", "Trending TV", "Networks", "Studios", "Upcoming")) page.performScrollToNode(hasText(text))
            page.performScrollToNode(hasText("Networks"))
            onNodeWithText("HBO").performClick()
            await("Listed")
            awaitAsked("HBO's shows") { "/discover/popular?" in it && "network=49" in it && "type=tv" in it }
            runOnIdle { nav.goBack() }
            await("HBO")
        }
    }

    @Test
    fun `filters narrow every row and stay while a list is open`() {
        for (formFactor in FormFactor.entries) app(formFactor) { nav ->
            await("Popular Movies")
            narrow(formFactor, "All genres", "Genre", "Horror")
            waitUntil("only what matches, without tiles", UiTimeoutMs) { !shown("Trending TV") && !shown("Genres") && shown("Popular Movies") }
            onNodeWithText("See all").performClick()
            await("Listed")
            runOnIdle { nav.goBack() }
            await("Popular Movies")
            assertTrue(!shown("Trending TV"))
            narrow(formFactor, "Any score", "Ratings", "Rated 8+")
            await("Nothing matches")
        }
    }

    @Test
    fun `films or shows alone keep the genres, which then open lists of that kind`() {
        for (formFactor in FormFactor.entries) app(formFactor) { nav ->
            await("Genres")
            onNode(hasText("TV shows") and hasAnySibling(hasText("All"))).performClick()
            awaitAsked("rows of shows") { "/discover/browse?" in it && "type=tv" in it }
            await("Popular Movies")
            onNodeWithText("Comedy").performClick()
            awaitAsked("comedy shows") { "/discover/popular?" in it && "genre=Comedy" in it && "type=tv" in it }
            await("Comedy shows")
            assertTrue(!shown("Popular"))
            runOnIdle { nav.goBack() }
        }
    }

    @Test
    fun `an admin puts a row on Home from the page itself`() {
        for (formFactor in FormFactor.entries) app(formFactor, isAdmin = true) { _ ->
            await("Popular Movies")
            onAllNodesWithText("Add to Home").onFirst().performClick()
            await("Save")
            onNode(hasSetTextAction() and hasText("Popular Movies")).assertExists()
            onNodeWithText("Save").performClick()
            awaitAsked("the row") { it.startsWith("PUT") }
            await("On Home")
        }
        app(FormFactor.Desktop) { _ ->
            await("Popular Movies")
            assertTrue(!shown("Add to Home"))
        }
    }

    @Test
    fun `a failure can be tried again`() = app(FormFactor.Desktop, Destination.Tab.Home) { nav ->
        failing = true
        runOnIdle { nav.navigate(Destination.Tab.Discover) }
        await("Couldn't load Discover")
        failing = false
        onNodeWithText("Retry").performClick()
        await("Popular Movies")
    }

    @Test
    fun `a remote goes straight down the page`() = app(FormFactor.TV) { _ ->
        await("Popular Movies")
        fun on(text: String) = onAllNodes(isFocused() and (hasText(text) or hasAnyDescendant(hasText(text)))).fetchSemanticsNodes().isNotEmpty()
        waitUntil("the first genre has focus", UiTimeoutMs) { on("Comedy") }
        for (next in listOf("Film in Popular Movies", "Film in Trending TV", "HBO", "Pixar", "Film in Upcoming")) {
            onRoot().performKeyInput { pressKey(Key.DirectionDown) }
            mainClock.advanceTimeBy(500)
            waitUntil("$next has focus", UiTimeoutMs) { on(next) }
        }
    }

    @Test
    fun `search is held to a genre and a score, and only asks about films and shows`() {
        for (formFactor in FormFactor.entries) app(formFactor, Destination.Tab.Home) { nav ->
            runOnIdle { nav.openSearch() }
            await("Genre")
            pick("Genre", "Comedy")
            pick("Score", "7+")
            await("Browse everything that matches")
            // A TV's field takes no text until its own keyboard is asked for; typed keys reach it from anywhere.
            if (formFactor == FormFactor.TV) onRoot().performKeyInput { listOf(Key.H, Key.O, Key.R, Key.R).forEach { pressKey(it) } }
            else onNode(hasSetTextAction()).performTextInput("horr")
            for (path in listOf("/admin/search/wall?", "/search/movies?", "/search/tv?"))
                awaitAsked(path) { path in it && "genre=Comedy" in it && "min_score=7" in it }
            await("Horrible Film")
            assertEquals(emptyList(), asked.filter { "livetv" in it || "iptv" in it })

            onNodeWithText("Browse Horror").performClick()
            await("Listed")
            awaitAsked("horror") { "/discover/popular?" in it && "genre=Horror" in it }
            runOnIdle { nav.goBack() }
            await("Horrible Film")
            assertTrue(shown("7+"), "the score was forgotten")
        }
    }

    @Test
    fun `filters without words open everything that matches`() = app(FormFactor.Desktop, Destination.Tab.Movies) { nav ->
        runOnIdle { nav.openSearch() }
        await("Year")
        pick("Year", "1990s")
        await("Browse everything that matches")
        onNodeWithText("Browse everything that matches").performClick()
        awaitAsked("films of the nineties") { "/discover/popular?" in it && "type=movie" in it && "from=1990-01-01" in it && "to=1999-12-31" in it }
    }

    @Test
    fun `books have no genre or score to narrow by`() = app(FormFactor.Desktop, Destination.Tab.Books) { nav ->
        runOnIdle { nav.openSearch() }
        waitForIdle()
        onNode(hasSetTextAction()).assertExists()
        assertTrue(!shown("Genre") && !shown("Score"))
    }
}
