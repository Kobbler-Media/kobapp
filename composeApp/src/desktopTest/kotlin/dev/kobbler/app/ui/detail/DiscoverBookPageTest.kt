package dev.kobbler.app.ui.detail

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.data.Book
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.detail.tvshow.detailPage
import dev.kobbler.app.ui.navigation.Destination
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DiscoverBookPageTest {

    private val synopsis = "A lone envoy is sent to a frozen world whose people are neither man nor woman, to win them over before the long winter closes in."

    private val routes = mapOf<String, (HttpExchange) -> String>(
        "/api/v1/admin/discover/book/hardcover/42" to { _ ->
            """{"media_type":"book","provider":"hardcover","details":{"title":"The Left Hand of Darkness",
               "authors":["Ursula K. Le Guin"],"description":"$synopsis","cover_url":"",
               "subjects":["Science Fiction","Classics"],"rating":4.2}}"""
        },
    )

    private fun discoverBook(formFactor: FormFactor, width: Int = 960, height: Int = 540, test: DesktopComposeUiTest.() -> Unit) =
        detailPage(Destination.DiscoverItemDetail("book", "hardcover", "42"), routes, formFactor = formFactor, width = width, height = height) {
            waitForIdle()
            test()
        }

    private fun DesktopComposeUiTest.bounds(text: String, substring: Boolean = true): DpRect =
        onNodeWithText(text, substring = substring).getUnclippedBoundsInRoot()

    @Test
    fun `on a TV and a desktop window it is the library book page`() =
        listOf(FormFactor.TV, FormFactor.Desktop).forEach { formFactor ->
            discoverBook(formFactor, height = if (formFactor == FormFactor.TV) 540 else 900) {
                onNodeWithText("Ursula K. Le Guin").assertExists()
                onNodeWithText("4.2").assertExists()
                assertEquals(0, onAllNodesWithText("Not in library", ignoreCase = true).fetchSemanticsNodes().size, "$formFactor")
                if (formFactor == FormFactor.TV) assertTrue(bounds(synopsis).width > 500.dp, "synopsis squeezed to ${bounds(synopsis).width}")
            }
        }

    @Test
    fun `on a phone it stacks as the library book page does`() = discoverBook(FormFactor.Phone, width = 412, height = 900) {
        val title = bounds("The Left Hand of Darkness")
        val page = bounds(synopsis)
        assertEquals(((page.left + page.right) / 2).value, ((title.left + title.right) / 2).value, 2f, "title not centred over the page: $title")
        val want = bounds("Want", substring = false)
        assertTrue(bounds(synopsis).top > want.bottom, "synopsis above Want")
    }

    @Test
    fun `what can be done with it is on one line, by name`() {
        for ((formFactor, width) in listOf(FormFactor.TV to 960, FormFactor.Desktop to 1280)) discoverBook(formFactor, width = width) {
            val row = listOf(
                onNodeWithText("Want"), onNodeWithContentDescription("Add to shelf"), onNodeWithContentDescription("Mark as finished"), onNodeWithContentDescription("More"),
            ).map { it.getUnclippedBoundsInRoot() }
            row.forEach { assertEquals(row.first().middle, it.middle, 2f, "$formFactor: $row") }
            assertEquals(row.sortedBy { it.left }, row, "$formFactor: out of order")
        }
        discoverBook(FormFactor.Phone, width = 412, height = 900) {
            val under = listOf("Add to shelf", "Mark as finished", "More").map { onNodeWithContentDescription(it).getUnclippedBoundsInRoot() }
            under.forEach { assertEquals(under.first().middle, it.middle, 2f, "$under") }
            assertTrue(under.first().top > bounds("Want", substring = false).bottom)
        }
    }

    @Test
    fun `a remote starts on Want and reaches the rest`() = discoverBook(FormFactor.TV) {
        val focused = { onAllNodes(isFocused()).fetchSemanticsNodes().last().let { it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: it.config.getOrNull(SemanticsProperties.Text)?.joinToString() } }
        val walked = List(4) { i ->
            if (i > 0) onAllNodes(isRoot()).onLast().performKeyInput { pressKey(Key.DirectionRight) }
            waitForIdle()
            focused()
        }
        assertEquals(listOf<String?>("Want", "Add to shelf", "Mark as finished", "More"), walked)
    }

    private val DpRect.middle get() = (top + bottom).value / 2

    private val libraryBook = Book(
        id = "b1", title = "The Dispossessed", author = "Ursula K. Le Guin", coverUrl = "",
        description = synopsis, genres = listOf("Science Fiction"), formats = listOf("epub"), rating = 4.1f,
    )

    private fun libraryPage(formFactor: FormFactor, width: Int, book: Book = libraryBook, test: DesktopComposeUiTest.() -> Unit) = runUiTest(width = width, height = 900) {
        setContent {
            KobappTheme(formFactor = formFactor) {
                BookDetailScreen(
                    book = book, api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"),
                    formFactor = formFactor, onBack = {}, onRead = {}, onListen = {},
                )
            }
        }
        waitForIdle()
        test()
    }

    @Test
    fun `the words and the buttons are at the left and the cover at the right`() {
        for ((formFactor, width) in listOf(FormFactor.TV to 960, FormFactor.Desktop to 1280, FormFactor.Desktop to 1900)) libraryPage(formFactor, width) {
            val title = bounds("The Dispossessed")
            val lead = bounds("Read", substring = false)
            val cover = onNodeWithTag(BookCoverTag).getUnclippedBoundsInRoot()
            val label = "$formFactor at $width"
            assertEquals(title.left.value, bounds(synopsis).left.value, 1f, "$label: the synopsis")
            assertTrue(lead.top > bounds(synopsis).bottom, "$label: the buttons come under the words")
            assertTrue(cover.left > bounds(synopsis).right && cover.left > width.dp / 2, "$label: the cover at $cover")
            assertEquals(0, onAllNodesWithText("Details").fetchSemanticsNodes().size, "$label: no Details panel")
        }
    }

    @Test
    fun `one line holds the lead, two named buttons and More`() {
        for (formFactor in listOf(FormFactor.TV, FormFactor.Desktop)) libraryPage(formFactor, 1280, libraryBook.copy(hasAudiobook = true, isInLibrary = true)) {
            val middles = listOf(
                onNodeWithText("Read"), onNodeWithContentDescription("Listen"), onNodeWithContentDescription("Add to shelf"), onNodeWithContentDescription("More"),
            ).map { it.getUnclippedBoundsInRoot().let { b -> (b.top + b.bottom).value / 2 } }
            middles.forEach { assertEquals(middles.first(), it, 2f, "$formFactor: $middles") }
        }
    }
}
