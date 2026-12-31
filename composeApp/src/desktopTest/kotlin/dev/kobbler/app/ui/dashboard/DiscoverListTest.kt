package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappColorsDefault
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.components.ratedLine
import dev.kobbler.app.ui.dashboard.home.releasedLabel
import dev.kobbler.app.ui.navigation.DesktopScaffold
import dev.kobbler.app.ui.navigation.Destination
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
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@OptIn(ExperimentalTestApi::class)
class DiscoverListTest {

    private lateinit var stub: StubServer
    private val asked = CopyOnWriteArrayList<Map<String, String>>()

    private fun title(id: Int, name: String = "Fresh $id") =
        """{"provider":"tmdb","provider_id":"$id","media_type":"movie","title":"$name","release_date":"2020-12-22","rating":7.14,"backdrop_url":"/img/$id"}"""

    private fun home(vararg sections: String) = """{"watch_next":[],"recently_added":[],"sections":[${sections.joinToString(",")}]}"""

    private fun row(name: String, seeAll: String?, item: String) =
        """{"title":"$name","section_key":"$name","sort_order":0,"see_all":$seeAll,"items":[$item]}"""

    private var home = home(row("New Releases", """{"list":"new"}""", title(1)), row("Kids on Netflix", null, title(2, "Trendy")))
    private val lists = CopyOnWriteArrayList<String>()

    private val routes = mapOf<String, (HttpExchange) -> String>(
        "/api/v1/admin/discover" to { _ -> home },
        "/api/v1/admin/discover/new/filters" to { _ -> """{"genres":["Comedy","Horror"],"services":[{"id":8,"name":"Netflix"},{"id":337,"name":"Disney Plus"}],"certificates":["PG","R"],"hides_owned":true}""" },
        "/api/v1/admin/discover/keywords" to { _ -> """[{"id":10051,"name":"heist"}]""" },
        "/api/v1/admin/discover/rows" to ::rows,
        "/api/v1/admin/discover/new" to ::answer,
        "/api/v1/admin/discover/popular" to ::answer,
        "/api/v1/admin/discover/trending" to ::answer,
        "/api/v1/admin/discover/movie/tmdb/1" to { _ -> """{"media_type":"movie","provider":"tmdb","details":{"title":"Fresh 1"}}""" },
    )

    private var kept = """[{"id":"popular-tv","title":"Popular TV","list":"popular","params":{"type":"tv"}},{"id":"c1","title":"Heists","list":"popular","params":{"keywords":"10051"},"custom":true}]"""

    private fun rows(ex: HttpExchange): String {
        if (ex.requestMethod == "PUT") {
            val put = Json.parseToJsonElement(stub.requestBodies.getValue("/api/v1/admin/discover/rows")).jsonObject.getValue("rows").toString()
            kept = put
        }
        return """{"rows":$kept}"""
    }

    private fun answer(ex: HttpExchange): String {
        val query = ex.requestURI.rawQuery.orEmpty().split("&").filter { "=" in it }.associate { it.substringBefore("=") to it.substringAfter("=") }
        lists += ex.requestURI.path.substringAfterLast("/")
        asked += query
        return when {
            query["genre"] == "Horror" -> """{"items":[${title(900, "Scary")}],"next_cursor":null}"""
            "cursor" in query -> """{"items":[${(40..60).joinToString(",") { title(it) }}],"next_cursor":null}"""
            else -> """{"items":[${(1..40).joinToString(",") { title(it) }}],"next_cursor":"40.-"}"""
        }
    }

    private fun DesktopComposeUiTest.shown(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun DesktopComposeUiTest.await(text: String) = waitUntil(text, UiTimeoutMs) { shown(text) }

    private fun DesktopComposeUiTest.settle() {
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    // The picture changes on virtual time, which waitUntil alone does not move.
    private fun DesktopComposeUiTest.awaitBackdrop(vararg ids: Int) = waitUntil("a backdrop of ${ids.first()}", UiTimeoutMs) {
        settle()
        ids.any { "/img/$it" in stub.requestBodies.keys }
    }

    private fun app(formFactor: FormFactor, width: Int = 1280, isAdmin: Boolean = true, test: DesktopComposeUiTest.(NavigationState) -> Unit) = runUiTest(width = width, height = 900) {
        DataCache.clear()
        asked.clear()
        StubServer(routes).use { server ->
            stub = server
            val nav = NavigationState()
            val api = KobblerApi(HttpClient(), stub.url, "token", isAdmin = isAdmin)
            setContent {
                val auth = AuthState(rememberCoroutineScope(), formFactor)
                CompositionLocalProvider(LocalAuthState provides auth, LocalFocusScopeStore provides FocusScopeStore()) {
                    KobappTheme(formFactor = formFactor) {
                        DesktopScaffold(nav = nav, navConfig = defaultNavConfig, api = api, formFactor = formFactor, player = null, gps = GlobalPlayerState())
                    }
                }
            }
            test(nav)
        }
    }

    @Test
    fun `a row with a whole list behind it ends in see all`() {
        for (formFactor in FormFactor.entries) runUiTest(width = 1280, height = 1400) {
            DataCache.clear()
            StubServer(routes).use { stub ->
                var opened = 0
                setContent {
                    KobappTheme(formFactor = formFactor) {
                        HomeScreen(KobblerApi(HttpClient(), stub.url, "token"), formFactor, onSeeAll = { opened++ })
                    }
                }
                await("Trendy")
                assertTrue(shown("2020 · 7.1"), "$formFactor: the card says when it came out")
                onNodeWithText("See all").performClick()
                waitForIdle()
                assertEquals(1, opened, "$formFactor")
            }
        }
    }

    @Test
    fun `see all opens the list the row is the start of, narrowed to that row`() {
        class Case(val seeAll: String, val list: String, val query: Map<String, String>, val chips: List<String>, val without: List<String> = emptyList())
        for (case in listOf(
            Case("""{"list":"popular","params":{"type":"tv"}}""", "popular", mapOf("type" to "tv", "sort" to "popular"), listOf("Popular", "Most popular")),
            Case("""{"list":"popular","params":{"service":"8"}}""", "popular", mapOf("sort" to "popular", "service" to "8"), listOf("Popular", "Netflix")),
            Case("""{"list":"popular","params":{"keywords":"10051"}}""", "popular", mapOf("sort" to "popular", "keywords" to "10051"), listOf("Popular", "heist")),
            Case("""{"list":"trending","params":{"type":"movie"}}""", "trending", mapOf("type" to "movie"), listOf("Trending", "This week"), without = listOf("Most popular")),
        )) {
            home = home(row("A row", case.seeAll, title(2, "Trendy")))
            app(FormFactor.Desktop) { nav ->
                await("See all")
                onNodeWithText("See all").performClick()
                waitUntil(case.seeAll, UiTimeoutMs) { nav.current == Destination.DiscoverList && shown("Fresh 1") && shown("Genre") }
                assertEquals(case.list to case.query, lists.last() to asked.last())
                for (chip in case.chips) assertTrue(shown(chip), "${case.seeAll}: $chip")
                for (chip in case.without) assertTrue(!shown(chip), "${case.seeAll}: $chip")
            }
        }
    }

    @Test
    fun `choices narrow the list and are asked of the server`() = app(FormFactor.Desktop) { nav ->
        nav.openDiscoverList(TitleFilter())
        await("Fresh 1")
        assertEquals(mapOf("sort" to "newest", "days" to "55000", "min_votes" to "10"), asked.first())

        for ((chip, choice) in listOf("Genre" to "Horror", "Any score" to "7+", "All time" to "Past year", "Newest" to "Highest rated")) {
            await(chip)
            onNodeWithText(chip).performClick()
            await(choice)
            onNodeWithText(choice).performClick()
            waitForIdle()
        }
        onNode(hasText("Movies") and hasAnySibling(hasText("All"))).performClick()
        waitUntil("the last question", UiTimeoutMs) { asked.last()["type"] == "movie" }
        assertEquals(
            mapOf("type" to "movie", "sort" to "rating", "days" to "365", "min_votes" to "10", "min_score" to "7", "genre" to "Horror"),
            asked.last(),
        )
        await("Scary")
        assertTrue(!shown("Fresh 1"))
    }

    @Test
    fun `the rest of the filters are behind one, and stand with the others once they narrow`() {
        for (formFactor in FormFactor.entries) app(formFactor, width = if (formFactor == FormFactor.Phone) 412 else 1280) { nav ->
            nav.openDiscoverList(TitleFilter())
            await("Fresh 1")
            fun choose(field: String, vararg choices: String) {
                onNodeWithText(field).performScrollTo().performClick()
                for (choice in choices) {
                    await(choice)
                    onNodeWithText(choice).performClick()
                    waitForIdle()
                }
            }
            onNodeWithText("More filters").run { if (formFactor == FormFactor.Phone) performScrollTo() else this }.performClick()
            await("Streaming on")
            choose("Streaming on", "Netflix", "Disney Plus", "Done")
            choose("Age rating", "R")
            choose("Titles you have", "Shown")
            onNodeWithText("Done").performClick()
            waitUntil("$formFactor: the filters are asked for", UiTimeoutMs) {
                asked.last().let { it["service"] == "8%2C337" && it["certificate"] == "R" && it["owned"] == "show" }
            }
            for (chip in listOf("Netflix, Disney Plus", "R", "Shown")) assertTrue(shown(chip), "$formFactor: $chip")
        }
    }

    @Test
    fun `a subject is found by typing it`() = app(FormFactor.Desktop) { nav ->
        nav.openDiscoverList(TitleFilter())
        await("Fresh 1")
        onNodeWithText("More filters").performClick()
        await("About")
        onNodeWithText("About").performClick()
        await("Heist, time travel…")
        onNode(hasSetTextAction()).performTextInput("hei")
        await("heist")
        onNodeWithText("heist").performClick()
        waitUntil("heists are asked for", UiTimeoutMs) { asked.last()["keywords"] == "10051" }
    }

    @Test
    fun `an admin keeps a narrowed list as a row on Home`() = app(FormFactor.Desktop) { nav ->
        nav.openDiscoverList(TitleFilter(genre = "Horror"))
        await("Add to Home")
        onNodeWithText("Add to Home").performClick()
        await("Save")
        onNodeWithText("Save").performClick()
        waitUntil("the row is saved", UiTimeoutMs) { "Horror" in kept }
        val rows = Json.parseToJsonElement(kept).jsonArray
        assertEquals(3, rows.size)
        assertEquals("New releases Horror", rows.first().jsonObject.getValue("title").jsonPrimitive.content)
    }

    @Test
    fun `only an admin is offered a row on Home`() = app(FormFactor.Desktop, isAdmin = false) { nav ->
        nav.openDiscoverList(TitleFilter())
        await("Fresh 1")
        assertTrue(!shown("Add to Home"))
    }

    @Test
    fun `Home's rows are hidden, taken away and put back`() {
        for (formFactor in FormFactor.entries) app(formFactor, width = if (formFactor == FormFactor.Phone) 412 else 1280) { nav ->
            nav.navigate(Destination.HomeRows)
            await("Popular TV")
            fun saved() = Json.parseToJsonElement(kept).jsonArray.map { it.jsonObject }
            onNodeWithContentDescription("Show Popular TV").performClick()
            waitUntil("$formFactor: it is hidden", UiTimeoutMs) { saved().first()["hidden"]?.jsonPrimitive?.boolean == true }
            onNodeWithContentDescription("Delete Heists").performClick()
            waitUntil("$formFactor: it is gone", UiTimeoutMs) { saved().size == 1 }
            onNodeWithText("Back to default").performClick()
            waitUntil("$formFactor: nothing of ours is kept", UiTimeoutMs) { saved().isEmpty() }
            kept = """[{"id":"popular-tv","title":"Popular TV","list":"popular","params":{"type":"tv"}},{"id":"c1","title":"Heists","list":"popular","params":{"keywords":"10051"},"custom":true}]"""
        }
    }

    @Test
    fun `a phone keeps its filters on one line that scrolls`() = app(FormFactor.Phone, width = 412) { nav ->
        nav.openDiscoverList(TitleFilter())
        await("Fresh 1")
        val tops = listOf("Genre", "All time", "Any score", "Newest", "More filters").map { onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertEquals(1, tops.toSet().size, "the filters start at $tops")
        onNodeWithText("Newest").performScrollTo().assertIsDisplayed().performClick()
        await("Highest rated")
    }

    @Test
    fun `a phone's filters and their options take a fingertip`() = app(FormFactor.Phone, width = 412) { nav ->
        nav.openDiscoverList(TitleFilter())
        await("Fresh 1")
        val chip = onNodeWithText("Any score")
        val drawn = chip.getUnclippedBoundsInRoot()
        val slack = (48.dp - (drawn.bottom - drawn.top)) / 2 - 1.dp
        for (off in listOf(-slack, drawn.bottom - drawn.top + slack)) {
            chip.performTouchInput { click(Offset(centerX, off.toPx())) }
            await("7+")
            val option = onNodeWithText("7+").getUnclippedBoundsInRoot()
            assertTrue(option.bottom - option.top >= 48.dp, "an option is ${option.bottom - option.top} high")
            onNodeWithText("7+").performTouchInput { click(Offset(right - 2f, bottom - 2f)) }
            waitUntil("7+ is asked for", UiTimeoutMs) { asked.last()["min_score"] == "7" }
            onNodeWithText("7+").performClick()
            await("Any score")
            onNodeWithText("Any score").performClick()
            waitUntil("any score is asked for", UiTimeoutMs) { "min_score" !in asked.last() }
        }
    }

    @Test
    fun `posters scroll away below the filters, not against them`() {
        for (formFactor in FormFactor.entries) app(formFactor, width = if (formFactor == FormFactor.Phone) 412 else 1280) { nav ->
            nav.openDiscoverList(TitleFilter())
            await("Fresh 1")
            val filters = onNodeWithText("Genre").getUnclippedBoundsInRoot().bottom
            val posters = onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Fresh ", substring = true))).getUnclippedBoundsInRoot().top
            assertTrue(posters - filters >= 8.dp, "$formFactor: ${posters - filters} between them")
        }
    }

    @Test
    fun `the backdrop follows the title pointed at`() = app(FormFactor.TV) { nav ->
        nav.openDiscoverList(TitleFilter())
        await("Fresh 1")
        awaitBackdrop(1)
        onNodeWithText("Fresh 3").requestFocus()
        awaitBackdrop(3)
    }

    @Test
    fun `a narrowed list opens on a backdrop of its own`() = app(FormFactor.Desktop) { nav ->
        nav.openDiscoverList(TitleFilter())
        await("Fresh 1")
        awaitBackdrop(1)
        onNodeWithText("Genre").performClick()
        await("Horror")
        onNodeWithText("Horror").performClick()
        await("Scary")
        awaitBackdrop(900)
    }

    @Test
    fun `on a phone the backdrop moves to the row a scroll stops on`() = app(FormFactor.Phone, width = 412) { nav ->
        nav.openDiscoverList(TitleFilter())
        await("Fresh 1")
        awaitBackdrop(1)
        repeat(3) {
            onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Fresh ", substring = true))).performTouchInput { swipeUp() }
            settle()
        }
        awaitBackdrop(*(2..60).toList().toIntArray())
    }

    @Test
    fun `a score is tinted by how good it is`() {
        val colors = KobappColorsDefault
        val tints = listOf(8f, 6f, 3f).map { ratedLine("Dec 8", it, colors).spanStyles.single().item.color }
        assertEquals(listOf(colors.ok, colors.warn, colors.err).map { lerp(colors.textLo, it, 0.7f) }, tints)
        assertEquals("Dec 8 · 7.1", ratedLine("Dec 8", 7.14f, colors).text)
        for (none in listOf(null, 0f)) assertEquals("Dec 8", ratedLine("Dec 8", none, colors).text)
    }

    @Test
    fun `scrolling on brings the next page and no title twice`() = app(FormFactor.Desktop) { nav ->
        nav.openDiscoverList(TitleFilter())
        await("Fresh 1")
        val grid = onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Fresh ", substring = true)))
        grid.performScrollToIndex(39)
        waitUntil("sixty titles, 40 not repeated", UiTimeoutMs) { runCatching { grid.performScrollToIndex(59) }.isSuccess }
        assertEquals("40.-", asked.last()["cursor"])
        await("Fresh 60")
    }

    @Test
    fun `back from a title returns to it without asking again`() = app(FormFactor.TV) { nav ->
        nav.openDiscoverList(TitleFilter())
        await("Fresh 1")
        onNodeWithText("Fresh 1").requestFocus()
        waitForIdle()
        press(Key.Enter)
        waitUntil("the title's page", UiTimeoutMs) { nav.current is Destination.DiscoverItemDetail }
        val before = asked.size
        press(Key.Back)
        waitUntil("focus on the title", UiTimeoutMs) {
            nav.current == Destination.DiscoverList && onAllNodes(isFocused() and hasText("Fresh 1")).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(before, asked.size)
    }

    @Test
    fun `a release is dated by how long ago it was`() {
        val today = LocalDate(2026, 12, 25)
        for ((date, label) in listOf(
            LocalDate(2027, 1, 8) to "Jan 8",
            LocalDate(2026, 12, 25) to "Today",
            LocalDate(2026, 12, 24) to "Yesterday",
            LocalDate(2026, 12, 17) to "8 days ago",
            LocalDate(2026, 11, 26) to "29 days ago",
            LocalDate(2026, 11, 25) to "1 month ago",
            LocalDate(2026, 9, 26) to "2 months ago",
            LocalDate(2025, 12, 26) to "11 months ago",
            LocalDate(2025, 12, 25) to "2025",
            LocalDate(1994, 9, 23) to "1994",
        )) assertEquals(label, releasedLabel(date, today), "$date")
    }

    private fun DesktopComposeUiTest.press(key: Key) {
        onRoot().performKeyInput { pressKey(key) }
        mainClock.advanceTimeBy(400)
        waitForIdle()
    }
}
