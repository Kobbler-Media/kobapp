package dev.kobbler.app.ui.detail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.DiscoverDetail
import dev.kobbler.app.data.DiscoverSeason
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.offline.JvmOfflineFs
import dev.kobbler.app.offline.OfflineEngine
import dev.kobbler.app.offline.OfflineIndex
import dev.kobbler.app.offline.OfflineStore
import dev.kobbler.app.offline.Reachability
import dev.kobbler.app.offline.stopAndDelete
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.offline.LocalOfflineEngine
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A title from Discover offers what a library title does: the press adds it, acts, and opens its library page. */
@OptIn(ExperimentalTestApi::class)
class DiscoverLibraryTest {

    private val add = "/api/v1/admin/discover/add"

    private fun title(type: String, seasons: List<DiscoverSeason>) = DiscoverDetail(
        mediaType = type, provider = "tmdb", title = "Stick", year = 2025, description = "A golfer.", posterUrl = "", backdropUrl = null,
        genres = emptyList(), rating = 7.5f, ratingCount = 321, cast = emptyList(), network = null, runtime = 45, authors = emptyList(), libraryId = null,
        wantStatus = null, isInLibrary = false, identifiers = mapOf("tmdb_id" to "42"), providerId = "42", seasons = seasons,
    )

    private val show = title("tv", listOf(DiscoverSeason(1, null, 2, null), DiscoverSeason(2, null, 2, null), DiscoverSeason(0, null, 1, null)))
    private val movie = title("movie", emptyList())
    private val book = title("book", emptyList()).copy(authors = listOf("Carl Hiaasen"))
    private val reading = "/api/v1/admin/books/lib-1/reading"
    private val shelves = "/api/v1/library/shelves"
    private val wantBook = "/api/v1/library/books/lib-1/want"

    private fun episodes(season: Int, idKey: String, numberKey: String, more: String = "") =
        (1..2).joinToString(",") { """{"$idKey":"e$season-$it","$numberKey":$it$more}""" }

    private val answers = mapOf<String, (HttpExchange) -> String>(
        add to { _ ->
            val seasons = (0..2).joinToString(",") { """{"season_id":"season-$it","season_number":$it,"episodes":[${episodes(it, "episode_id", "episode_number")}]}""" }
            """{"media_type":"show","media_id":"lib-1","seasons":[$seasons]}"""
        },
        "/api/v1/admin/tv/shows/lib-1" to { _ ->
            val seasons = (1..2).joinToString(",") { s ->
                val eps = (1..2).joinToString(",") { """{"id":"e$s-$it","episode_identifier":"$it","episode_sort_order":$it,"title":"S${s}E$it","runtime":45}""" }
                """{"id":"season-$s","season_identifier":"$s","season_sort_order":$s,"episodes":[$eps]}"""
            }
            """{"id":"lib-1","title":"Stick","year":2025,"seasons":[$seasons]}"""
        },
        "/api/v1/admin/movies/lib-1" to { _ -> """{"id":"lib-1","title":"Stick","year":2025}""" },
        shelves to { _ -> """{"items":[{"id":"s1","name":"Holiday","book_count":1}]}""" },
        "/api/v1/admin/tv/episodes/bulk" to { _ -> """{"updated":2}""" },
        "/api/v1/admin/stream/search" to { _ -> """{"options":[]}""" },
        "/api/v1/library/stats" to { _ -> """{"kobload_configured":true}""" },
    ) + (1..2).associate { n ->
        "/api/v1/admin/discover/tv/tmdb/42/season/$n" to { _: HttpExchange ->
            """{"episodes":[{"episode_number":1,"title":"S${n}E1 title"},{"episode_number":2,"title":"S${n}E2 title"}]}"""
        }
    } + listOf(
        "/api/v1/admin/tv/shows/lib-1/rating", "/api/v1/admin/tv/shows/lib-1/want-all-missing",
        "/api/v1/admin/tv/episodes/e1-2/watch-state", "/api/v1/admin/tv/episodes/e1-2/watch-state/earlier",
        "/api/v1/admin/movies/lib-1/watch-state", reading, wantBook, "$shelves/s1/items",
    ).associateWith { { _: HttpExchange -> "{}" } }

    private class Act(
        val name: String,
        val title: DiscoverDetail,
        /** What the library's own call goes to, and what its body holds. */
        val path: String,
        val sends: String = "",
        val seasons: List<Int> = emptyList(),
        val opensSeason: String? = null,
        val saved: (OfflineIndex) -> Boolean = { true },
        val press: DesktopComposeUiTest.() -> Unit,
    )

    private val getShow = "/api/v1/admin/tv/shows/lib-1"

    private val acts = listOf(
        Act("rate a show", show, "$getShow/rating", """"rating":4""") { rate() },
        Act("rate a film", movie, "/api/v1/admin/movies/lib-1/watch-state", """"rating":4""") { rate() },
        Act("rate a book", book, reading, """"rating":4""") { rate() },
        Act("finished book", book, reading, """"status":"finished"""") { performAction("Mark as finished") },
        Act("book on a shelf", book, "$shelves/s1/items", "lib-1") {
            performAction("Add to shelf")
            choose("Holiday")
        },
        Act("watched film", movie, "/api/v1/admin/movies/lib-1/watch-state", """"watched":true""") { performAction("Mark as watched") },
        Act("save a film", movie, "/api/v1/admin/movies/lib-1", saved = { "lib-1" in it.ids() }) { performAction("Download") },
        Act("save every episode", show, getShow, seasons = listOf(1, 2, 0), saved = { it.ids() == setOf("e1-1", "e1-2", "e2-1", "e2-2") && "lib-1" in it.subscriptions }) {
            performAction("Save all episodes offline")
        },
        Act("save what comes next", show, getShow, seasons = listOf(1, 2, 0), saved = { it.ids().isEmpty() && "lib-1" in it.subscriptions }) {
            performAction("Save new episodes offline")
        },
        Act("want what is missing", show, "$getShow/want-all-missing", seasons = listOf(1, 2, 0), opensSeason = "season-0") {
            performAction("Want")
            choose("Just the missing ones, once")
        },
        Act("watched season", show, "/api/v1/admin/tv/episodes/bulk", "e2-2", listOf(2), "season-2") { fromSeason(2, "Mark season 2 watched") },
        Act("save a season", show, getShow, seasons = listOf(2), opensSeason = "season-2", saved = { it.ids() == setOf("e2-1", "e2-2") }) { fromSeason(2, "Save season 2 offline") },
        Act("watched episode", show, "/api/v1/admin/tv/episodes/e1-2/watch-state", """"watched":true""", listOf(1), "season-1") { pickFromEpisode(2, "Mark as watched") },
        Act("watched up to an episode", show, "/api/v1/admin/tv/episodes/e1-2/watch-state/earlier", """"watched":true""", listOf(1), "season-1") {
            pickFromEpisode(2, "Mark earlier episodes watched")
        },
        Act("save an episode", show, getShow, seasons = listOf(1), opensSeason = "season-1", saved = { it.ids() == setOf("e1-2") }) { pickFromEpisode(2, "Save offline") },
        Act("show on kids profiles", show, getShow, """"kids_override":true""") { allowKids() },
        Act("film on kids profiles", movie, "/api/v1/admin/movies/lib-1", """"kids_override":true""") { allowKids() },
    )

    private fun OfflineIndex.ids() = items.values.map { it.mediaId }.toSet()

    private fun DesktopComposeUiTest.choose(label: String) {
        waitUntil(label, UiTimeoutMs) { rowHas(label) }
        onNodeWithText(label).performClick()
        waitForIdle()
    }

    private fun DesktopComposeUiTest.rate() {
        performAction("Rate")
        waitUntil("the stars", UiTimeoutMs) { rowHas("4 stars") }
        onNodeWithContentDescription("4 stars").performClick()
        waitForIdle()
    }

    private fun DesktopComposeUiTest.allowKids() {
        openManage()
        choose("By rating")
        choose("Always show")
    }

    private fun DesktopComposeUiTest.fromSeason(number: Int, option: String) {
        choose("Season $number")
        onNode(hasContentDescription("Season $number options", substring = true), useUnmergedTree = true).performClick()
        choose(option)
    }

    private fun page(
        title: DiscoverDetail,
        fails: (path: String) -> Boolean = { false },
        canWant: Boolean = true,
        test: DesktopComposeUiTest.(StubServer, OfflineStore, MutableList<Triple<String, String, String?>>) -> Unit,
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val root = Files.createTempDirectory("discover-library").toFile()
        try {
            val store = OfflineStore(JvmOfflineFs(root), scope)
            val engine = OfflineEngine(store, Reachability(scope), scope, startProxy = { null })
            DataCache.clear()
            runUiTest(width = 1280, height = 1400) {
                StubServer(answers, codeFor = { path, _ -> 500.takeIf { fails(path) } }).use { stub ->
                    val api = KobblerApi(HttpClient(), stub.url, "token", canWant = canWant, canManageKids = canWant).also { it.canStream = true }
                    val opened = mutableListOf<Triple<String, String, String?>>()
                    setContent {
                        KobappTheme(formFactor = FormFactor.Desktop) {
                            CompositionLocalProvider(LocalOfflineEngine provides engine) {
                                DiscoverDetailScreen(
                                    detail = title, api = api, formFactor = FormFactor.Desktop, player = null, gps = GlobalPlayerState(), onBack = {},
                                    onViewInLibrary = { type, id -> opened += Triple(type, id, null) },
                                    onViewSeason = { id, season -> opened += Triple("tv", id, season) },
                                )
                            }
                        }
                    }
                    waitForIdle()
                    test(stub, store, opened)
                }
            }
        } finally {
            scope.stopAndDelete(root)
        }
    }

    private fun StubServer.addedSeasons(): List<Int> =
        Json.parseToJsonElement(requestBodies.getValue(add)).jsonObject["seasons"]?.jsonArray?.map { it.jsonPrimitive.int }.orEmpty()

    @Test
    fun `one press adds the title, acts on it and opens it in the library`() {
        for (act in acts) page(act.title) { stub, store, opened ->
            act.press(this)
            waitUntil("${act.name}: the library page opens", UiTimeoutMs) { opened.isNotEmpty() }
            assertEquals(listOf<Triple<String, String, String?>>(Triple(act.title.mediaType, "lib-1", act.opensSeason)), opened, act.name)
            assertTrue(stub.requestBodies.getValue(act.path).contains(act.sends), "${act.name} sent ${stub.requestBodies[act.path]}")
            assertEquals(act.seasons, stub.addedSeasons(), act.name)
            assertTrue(act.saved(store.index.value), "${act.name} saved ${store.index.value}")
        }
    }

    @Test
    fun `what is added is the title on the page`() = page(movie) { stub, _, opened ->
        performAction("Mark as watched")
        waitUntil("added", UiTimeoutMs) { opened.isNotEmpty() }
        val sent = Json.parseToJsonElement(stub.requestBodies.getValue(add)).jsonObject
        val expected = mapOf("media_type" to "movie", "provider" to "tmdb", "provider_id" to "42", "title" to "Stick", "year" to "2025", "rating_count" to "321", "runtime" to "45")
        assertEquals(expected, expected.mapValues { (key, _) -> sent[key]?.jsonPrimitive?.content })
    }

    @Test
    fun `a book is wanted from its button and from Manage, once it is added`() {
        for (press in listOf<DesktopComposeUiTest.() -> Unit>({ performAction("Want") }, { openManage(); choose("Add to Wanted") })) page(book) { stub, _, opened ->
            press()
            waitUntil("the library page opens", UiTimeoutMs) { opened.isNotEmpty() }
            assertEquals<List<Any>>(listOf(Triple("book", "lib-1", null)), opened)
            val sent = Json.parseToJsonElement(stub.requestBodies.getValue(add)).jsonObject
            assertEquals("book", sent["media_type"]?.jsonPrimitive?.content)
            assertEquals(listOf("Carl Hiaasen"), sent["authors"]?.jsonArray?.map { it.jsonPrimitive.content })
            assertTrue(wantBook in stub.requestBodies)
        }
    }

    @Test
    fun `a title that cannot be added says so, and nothing else is asked`() {
        for (act in acts) page(act.title, fails = { it == add }) { stub, store, opened ->
            act.press(this)
            waitUntil("${act.name}: told", UiTimeoutMs) { rowHas("Could not add it to your library") }
            assertEquals(emptyList(), opened, act.name)
            assertEquals(null, stub.requestBodies[act.path], act.name)
            assertEquals(OfflineIndex().items, store.index.value.items, act.name)
        }
    }

    @Test
    fun `an action refused after the title was added says both, and can be pressed again`() {
        for (act in acts) {
            var refused = true
            page(act.title, fails = { refused && it == act.path }) { _, _, opened ->
                act.press(this)
                waitUntil("${act.name}: told", UiTimeoutMs) {
                    onAllNodes(hasText("It is in your library now.", substring = true)).fetchSemanticsNodes().isNotEmpty()
                }
                assertEquals(emptyList(), opened, act.name)
                refused = false
                act.press(this)
                waitUntil("${act.name}: second press", UiTimeoutMs) { opened.isNotEmpty() }
            }
        }
    }

    @Test
    fun `whoever may not add to the library is offered none of it`() {
        for (title in listOf(show, movie, book)) page(title, canWant = false) { _, _, _ ->
            openOverflowIfAny()
            for (label in listOf("Rate", "Mark as watched", "Add to shelf", "Mark as finished", "Download", "Save all episodes offline", "Save new episodes offline", "Manage", "Want", "Watchlist", "Season 1 options")) {
                assertEquals(false, rowHas(label), "${title.mediaType}: $label")
            }
        }
    }
}
