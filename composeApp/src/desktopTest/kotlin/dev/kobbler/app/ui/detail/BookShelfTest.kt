package dev.kobbler.app.ui.detail

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.Book
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class BookShelfTest {

    private val book = Book(id = "b1", title = "Thud!", author = "Pratchett", coverUrl = "", formats = listOf("epub"), isInLibrary = true)
    private val shelves = "/api/v1/library/shelves"
    private val reading = "/api/v1/admin/books/b1/reading"

    private val fileless = book.copy(formats = emptyList(), isInLibrary = false, wantStatus = "none")
    private val want = "/api/v1/library/books/b1/want"
    private val skip = "/api/v1/library/books/b1/skip"

    private fun page(
        status: String = "null",
        shown: Book = book,
        codeFor: (String, String) -> Int? = { _, _ -> null },
        test: DesktopComposeUiTest.(StubServer) -> Unit,
    ) = StubServer(
        mapOf<String, (HttpExchange) -> String>(
            shelves to { if (it.requestMethod == "POST") """{"id":"new"}""" else """{"items":[{"id":"s1","name":"Holiday","book_count":1}]}""" },
            "$shelves/s1/items" to { "{}" },
            "$shelves/new/items" to { "{}" },
            reading to { """{"status":$status}""" },
            want to { "{}" },
            skip to { "{}" },
        ),
        codeFor = codeFor,
    ).use { stub ->
        DataCache.clear()
        runUiTest(width = 1280, height = 900) {
            setContent {
                KobappTheme(formFactor = FormFactor.Desktop) {
                    BookDetailScreen(shown, KobblerApi(HttpClient(), stub.url, "token"), FormFactor.Desktop, onBack = {}, onRead = {}, onListen = {})
                }
            }
            test(stub)
        }
    }

    private fun DesktopComposeUiTest.says(text: String) = waitUntil(text, UiTimeoutMs) { rowHas(text) }

    @Test
    fun `a book goes on a shelf that is there`() = page { stub ->
        performAction("Add to shelf")
        says("Holiday")
        onNodeWithText("Holiday").performClick()
        says("Added to Holiday")
        assertEquals("""{"book_ids":["b1"]}""", stub.requestBodies["$shelves/s1/items"])
    }

    @Test
    fun `a book goes on a new shelf`() = page { stub ->
        performAction("Add to shelf")
        says("New shelf")
        onNodeWithText("New shelf").performClick()
        onNode(hasSetTextAction()).performTextInput("Discworld")
        onNodeWithText("Add").performClick()
        says("Added to Discworld")
        assertEquals("""{"name":"Discworld"}""", stub.requestBodies[shelves])
        assertEquals("""{"book_ids":["b1"]}""", stub.requestBodies["$shelves/new/items"])
    }

    @Test
    fun `a book without a file leads with Want and has the rest beside it`() = page(shown = fileless) { stub ->
        waitUntil("the saved status", UiTimeoutMs) { rowHas("Mark as finished") }
        assertOfferedOnce("Add to shelf", "Mark as finished", "Rate")
        for (label in listOf("Read", "Listen")) assertEquals(false, rowHas(label), label)
    }

    @Test
    fun `a book without a file is wanted and no longer wanted from Manage`() {
        for ((status, press, asked) in listOf(Triple("none", "Add to Wanted", want), Triple("wanted", "Remove from Wanted", skip))) {
            page(shown = fileless.copy(wantStatus = status)) { stub ->
                openManage()
                onNodeWithText(press).performClick()
                waitUntil(press, UiTimeoutMs) { asked in stub.requestBodies }
            }
        }
    }

    @Test
    fun `a shelf that will not take it says so`() = page(codeFor = { path, _ -> 500.takeIf { path == "$shelves/s1/items" } }) {
        performAction("Add to shelf")
        says("Holiday")
        onNodeWithText("Holiday").performClick()
        says("Could not add it to Holiday")
    }

    @Test
    fun `a book is marked finished and not read again`() {
        for ((saved, label, sent, next) in listOf(
            listOf("null", "Mark as finished", "finished", "Read again"),
            listOf("\"finished\"", "Mark as not read", "", "Read"),
        )) {
            val asked = ConcurrentLinkedQueue<String>()
            page(saved, codeFor = { path, body -> if (path == reading) asked += body; null }) {
                waitUntil("the saved status", UiTimeoutMs) { rowHas(if (sent.isEmpty()) "Read again" else "Read") }
                performAction(label)
                waitUntil(next, UiTimeoutMs) { rowHas(next) }
                waitUntil("$label is sent", UiTimeoutMs) { """{"status":"$sent"}""" in asked }
            }
        }
    }

    @Test
    fun `a status that will not save goes back`() = page(codeFor = { _, body -> 500.takeIf { "finished" in body } }) {
        performAction("Mark as finished")
        says("Could not update your reading status")
        says("Read")
        assertEquals(false, rowHas("Read again"))
    }
}
