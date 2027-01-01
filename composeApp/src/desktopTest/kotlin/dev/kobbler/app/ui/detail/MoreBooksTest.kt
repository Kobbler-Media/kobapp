package dev.kobbler.app.ui.detail

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.detail.tvshow.detailPage
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.navigation.NavigationState
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class MoreBooksTest {

    private fun routes(more: String) = mapOf<String, (HttpExchange) -> String>(
        "/api/v1/library/books/b1" to { _ -> """{"id":"b1","title":"The Dispossessed","formats":["epub"],"is_in_library":true}""" },
        "/api/v1/library/books/b1/recommendations" to { _ -> more },
    )

    private val lathe = """[{"id":"b2","title":"The Lathe of Heaven","authors":["Ursula K. Le Guin"],"series_name":null,"series_index":null,"reason":"same_author","progress_percent":null}]"""

    @Test
    fun `a book leads on to the ones beside it`() {
        for (formFactor in FormFactor.entries) {
            val nav = NavigationState()
            detailPage(Destination.BookDetail("b1"), routes(lathe), nav = nav, formFactor = formFactor, width = if (formFactor == FormFactor.Phone) 412 else 1280, height = 1400) {
                waitUntil("$formFactor: the rail", UiTimeoutMs) { rowHas("The Lathe of Heaven") }
                onNodeWithText("More like this").assertExists()
                onNodeWithText("The Lathe of Heaven").performScrollTo().performClick()
                waitForIdle()
                assertEquals<Destination>(Destination.BookDetail("b2"), nav.current, "$formFactor")
            }
        }
    }

    @Test
    fun `nothing beside it leaves no heading`() = detailPage(Destination.BookDetail("b1"), routes("[]"), formFactor = FormFactor.Desktop) {
        waitUntil(timeoutMillis = UiTimeoutMs) { rowHas("Read") }
        waitForIdle()
        assertEquals(0, onAllNodesWithText("More like this").fetchSemanticsNodes().size)
    }
}
