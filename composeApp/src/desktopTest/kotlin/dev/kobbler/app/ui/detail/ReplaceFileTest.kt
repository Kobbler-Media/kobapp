package dev.kobbler.app.ui.detail

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.input.key.Key
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.Book
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Movie
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.detail.tvshow.focusedText
import dev.kobbler.app.ui.detail.tvshow.press
import dev.kobbler.app.ui.detail.tvshow.showPage
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** An admin swaps a broken library file for a fresh search, as the web's file list offers. */
@OptIn(ExperimentalTestApi::class)
class ReplaceFileTest {

    private val movie = Movie(id = "m1", title = "Heat", year = 1995, posterUrl = "", filePath = "stream")
    private val book = Book(id = "b1", title = "Thud!", author = "Pratchett", coverUrl = "", formats = listOf("epub"), isInLibrary = true)

    private fun videoFile(id: String, name: String, quality: String, release: String? = null) =
        """{"id":"$id","file_path":"/media/$name","file_size":4200000000,"format":"mkv","quality":"$quality","release_title":${release?.let { "\"$it\"" } ?: "null"},"available":true}"""

    private fun replaced(stub: StubServer, path: String): String? =
        stub.requestBodies[path]?.let { Json.parseToJsonElement(it).jsonObject }?.let { body ->
            assertEquals(JsonNull, body["reason"], "reason is sent as null")
            body.getValue("file_id").jsonPrimitive.content
        }

    private fun moviePage(
        files: String,
        canWant: Boolean = true,
        canDelete: Boolean = true,
        formFactor: FormFactor = FormFactor.Desktop,
        replaceCode: Int = 200,
        test: DesktopComposeUiTest.(StubServer) -> Unit,
    ) = runUiTest(width = 1280, height = 900) {
        DataCache.clear()
        val routes = mapOf<String, (HttpExchange) -> String>(
            "/api/v1/admin/movies/m1/files" to { _ -> files },
            REPLACE_MOVIE to { _ -> if (replaceCode == 200) "{}" else """{"error":"File not found"}""" },
        )
        StubServer(routes, codes = mapOf(REPLACE_MOVIE to replaceCode)).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token", canWant = canWant, canDelete = canDelete)
            setContent {
                KobappTheme(formFactor = formFactor) {
                    MovieDetailScreen(movie = movie, api = api, formFactor = formFactor, onBack = {}, onPlay = {}, onWatchedChanged = {})
                }
            }
            waitForIdle()
            test(stub)
        }
    }

    private fun DesktopComposeUiTest.confirmReplace() {
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText(CONFIRM_TEXT).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Replace").performClick()
        waitForIdle()
    }

    private fun DesktopComposeUiTest.awaitToast(text: String) =
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun `a movie's only file is replaced after a confirm, and the page refetches`() =
        moviePage("[${videoFile("f1", "Heat.1995.1080p.mkv", "1080p")}]") { stub ->
            val before = DataCache.versionOf("movie-m1")
            performAction("Replace file")
            confirmReplace()
            waitUntil(timeoutMillis = UiTimeoutMs) { replaced(stub, REPLACE_MOVIE) != null }
            assertEquals("f1", replaced(stub, REPLACE_MOVIE))
            awaitToast("Replacement search started")
            assertTrue(DataCache.versionOf("movie-m1") > before, "the movie page is refetched")
        }

    @Test
    fun `with several files, the one picked is the one replaced`() = moviePage(
        "[${videoFile("f1", "Heat.1995.1080p.mkv", "1080p")},${videoFile("f2", "Heat.1995.2160p.mkv", "2160p")}]",
    ) { stub ->
        performAction("Replace file")
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Heat.1995.2160p.mkv").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Heat.1995.2160p.mkv").performClick()
        confirmReplace()
        waitUntil(timeoutMillis = UiTimeoutMs) { replaced(stub, REPLACE_MOVIE) != null }
        assertEquals("f2", replaced(stub, REPLACE_MOVIE))
    }

    @Test
    fun `each version is named by the release it was downloaded as`() = moviePage(
        "[${videoFile("f1", "Heat.1995.1080p.mkv", "1080p", release = "Heat.1995.1080p.BluRay.x264-GRP")},${videoFile("f2", "Heat.1995.2160p.mkv", "2160p")}]",
    ) {
        performAction("Replace file")
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Heat.1995.1080p.BluRay.x264-GRP").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Heat.1995.2160p.mkv").assertExists()
    }

    @Test
    fun `cancelling the confirm replaces nothing`() = moviePage("[${videoFile("f1", "Heat.mkv", "1080p")}]") { stub ->
        performAction("Replace file")
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText(CONFIRM_TEXT).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Cancel").performClick()
        waitForIdle()
        assertFalse(REPLACE_MOVIE in stub.requestBodies)
    }

    @Test
    fun `a refusal is shown as the server's own message`() =
        moviePage("[${videoFile("f1", "Heat.mkv", "1080p")}]", replaceCode = 404) {
            performAction("Replace file")
            confirmReplace()
            awaitToast("File not found")
        }

    @Test
    fun `a viewer is not offered it`() = moviePage("[]", canWant = false, canDelete = false) {
        openOverflowIfAny()
        assertFalse(rowHas("Replace file"))
    }

    @Test
    fun `a contributor is not offered it, as replacing deletes the file`() =
        moviePage("[${videoFile("f1", "Heat.mkv", "1080p")}]", canDelete = false) {
            openOverflowIfAny()
            assertFalse(rowHas("Replace file"))
        }

    @Test
    fun `on a TV, the picker and the confirm take focus and walk in order`() = moviePage(
        "[${videoFile("f1", "Heat.1995.1080p.mkv", "1080p")},${videoFile("f2", "Heat.1995.2160p.mkv", "2160p")}]",
        formFactor = FormFactor.TV,
    ) { stub ->
        performAction("Replace file")
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Heat.1995.2160p.mkv").fetchSemanticsNodes().isNotEmpty() }
        stepTo(Key.Tab) { it?.startsWith("Heat.1995.2160p.mkv") == true }
        press(Key.Enter)
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText(CONFIRM_TEXT).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("Cancel", focusedText(), "a destructive confirm opens on Cancel")
        stepTo(Key.Tab) { it == "Replace" }
        press(Key.Enter)
        waitUntil(timeoutMillis = UiTimeoutMs) { replaced(stub, REPLACE_MOVIE) != null }
        assertEquals("f2", replaced(stub, REPLACE_MOVIE))
    }

    @Test
    fun `an episode's file is replaced from its row menu`() = showPage(
        routes = mapOf(
            "/api/v1/admin/tv/episodes/e3-3/files" to { _ -> "[${videoFile("ef1", "Show.S03E03.mkv", "720p")}]" },
            REPLACE_EPISODE to { _ -> "{}" },
        ),
        formFactor = FormFactor.Desktop,
    ) { stub ->
        val before = DataCache.versionOf("show-show-1")
        openEpisodeMenu("S3E3 title")
        onNodeWithText("Replace file").performClick()
        confirmReplace()
        waitUntil(timeoutMillis = UiTimeoutMs) { replaced(stub, REPLACE_EPISODE) != null }
        assertEquals("ef1", replaced(stub, REPLACE_EPISODE))
        awaitToast("Replacement search started")
        assertTrue(DataCache.versionOf("show-show-1") > before, "the show page is refetched")
    }

    @Test
    fun `a viewer's episode menu does not offer it`() = showPage(formFactor = FormFactor.Desktop, canWant = false, canDelete = false) {
        openEpisodeMenu("S3E3 title")
        assertTrue(onAllNodesWithText("Mark earlier episodes watched").fetchSemanticsNodes().isNotEmpty())
        assertTrue(onAllNodesWithText("Replace file").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `a contributor's episode menu does not offer it`() = showPage(formFactor = FormFactor.Desktop, canDelete = false) {
        openEpisodeMenu("S3E3 title")
        assertTrue(onAllNodesWithText("Mark earlier episodes watched").fetchSemanticsNodes().isNotEmpty())
        assertTrue(onAllNodesWithText("Replace file").fetchSemanticsNodes().isEmpty())
    }

    // Tab, not the D-pad: the arrows reach focus through the scaffold on desktop and natively
    // on Android, and a dialog's window has neither here. Either walks the same focus order.
    private fun DesktopComposeUiTest.stepTo(key: Key, target: (String?) -> Boolean) {
        repeat(6) {
            if (target(focusedText())) return
            press(key)
        }
        assertTrue(target(focusedText()), "focus stopped on ${focusedText()}")
    }

    private fun DesktopComposeUiTest.openEpisodeMenu(title: String) {
        onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(title))
        onAllNodesWithText(title).onFirst().performTouchInput { longClick() }
        waitForIdle()
    }

    @Test
    fun `a book's file is replaced from its actions`() = runUiTest(width = 1280, height = 900) {
        DataCache.clear()
        val routes = mapOf<String, (HttpExchange) -> String>(
            "/api/v1/library/books/b1/files" to { _ ->
                """{"files":[{"id":"bf1","format":"epub","size_bytes":800000,"filename":"Thud.epub","file_path":"/books/Thud.epub","available":true}],"audio_files":[]}"""
            },
            REPLACE_BOOK to { _ -> "{}" },
        )
        StubServer(routes).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token", canDelete = true)
            setContent {
                KobappTheme(formFactor = FormFactor.Desktop) {
                    BookDetailScreen(book = book, api = api, formFactor = FormFactor.Desktop, onBack = {}, onRead = {}, onListen = {})
                }
            }
            waitForIdle()
            val before = DataCache.versionOf("book-b1")
            performAction("Replace file")
            confirmReplace()
            waitUntil(timeoutMillis = UiTimeoutMs) { replaced(stub, REPLACE_BOOK) != null }
            assertEquals("bf1", replaced(stub, REPLACE_BOOK))
            awaitToast("Replacement search started")
            assertTrue(DataCache.versionOf("book-b1") > before, "the book page is refetched")
        }
    }

    private fun audioFile(id: String, index: Int) =
        """{"id":"$id","file_index":$index,"format":"MP3","filename":"Thud-0$index.mp3","file_size":40000000,"duration_seconds":3600.0,"available":true}"""

    private fun bookPage(
        book: Book,
        files: String,
        test: DesktopComposeUiTest.(StubServer) -> Unit,
    ) = runUiTest(width = 1280, height = 900) {
        DataCache.clear()
        val routes = mapOf<String, (HttpExchange) -> String>(
            "/api/v1/library/books/${book.id}/files" to { _ -> files },
            "/api/v1/admin/library/audiobook/${book.id}/replace" to { _ -> "{}" },
        )
        StubServer(routes).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token", canDelete = true)
            setContent {
                KobappTheme(formFactor = FormFactor.Desktop) {
                    BookDetailScreen(book = book, api = api, formFactor = FormFactor.Desktop, onBack = {}, onRead = {}, onListen = {})
                }
            }
            waitForIdle()
            test(stub)
        }
    }

    private val audiobook = Book(id = "b2", title = "Thud!", author = "Pratchett", coverUrl = "", hasAudiobook = true, isInLibrary = true)
    private val audioOnly =
        """{"files":[],"audio_files":[${audioFile("a1", 0)},${audioFile("a2", 1)},${audioFile("a3", 2)}],"audio_summary":{"count":3,"total_size":120000000,"total_duration_seconds":10800.0,"format":"MP3"}}"""

    @Test
    fun `an audiobook is replaced whole, after a confirm that says so`() = bookPage(audiobook, audioOnly) { stub ->
        val before = DataCache.versionOf("book-b2")
        performAction("Replace file")
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText(AUDIOBOOK_CONFIRM_TEXT).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Replace").performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { replaced(stub, REPLACE_AUDIOBOOK) != null }
        assertEquals("a1", replaced(stub, REPLACE_AUDIOBOOK), "any track names the audiobook; the server takes them all")
        awaitToast("Replacement search started")
        assertTrue(DataCache.versionOf("book-b2") > before, "the book page is refetched")
    }

    @Test
    fun `a book with both offers its ebook and its audiobook, and replaces the one picked`() = bookPage(
        audiobook.copy(formats = listOf("epub")),
        """{"files":[{"id":"bf1","format":"epub","size_bytes":800000,"filename":"Thud.epub","file_path":"/books/Thud.epub","available":true}],""" +
            audioOnly.removePrefix("""{"files":[],"""),
    ) { stub ->
        performAction("Replace file")
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Thud.epub").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Audiobook").performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText(AUDIOBOOK_CONFIRM_TEXT).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Replace").performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { replaced(stub, REPLACE_AUDIOBOOK) != null }
        assertEquals("a1", replaced(stub, REPLACE_AUDIOBOOK))
        assertFalse(REPLACE_BOOK_B2 in stub.requestBodies, "the ebook stays")
    }

    @Test
    fun `a viewer's book page does not offer it`() = runUiTest(width = 1280, height = 900) {
        setContent {
            KobappTheme(formFactor = FormFactor.Desktop) {
                BookDetailScreen(
                    book = book, api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token", canWant = false),
                    formFactor = FormFactor.Desktop, onBack = {}, onRead = {}, onListen = {},
                )
            }
        }
        waitForIdle()
        openOverflowIfAny()
        assertFalse(rowHas("Replace file"))
    }

    private companion object {
        const val REPLACE_MOVIE = "/api/v1/admin/library/movie/m1/replace"
        const val REPLACE_EPISODE = "/api/v1/admin/library/tv_episode/e3-3/replace"
        const val REPLACE_BOOK = "/api/v1/admin/library/book/b1/replace"
        const val REPLACE_AUDIOBOOK = "/api/v1/admin/library/audiobook/b2/replace"
        const val REPLACE_BOOK_B2 = "/api/v1/admin/library/book/b2/replace"
        const val CONFIRM_TEXT = "Replace this file? The current file will be deleted and a new search started."
        const val AUDIOBOOK_CONFIRM_TEXT = "Replace this audiobook? All of its files will be deleted and a new search started."
    }
}
