package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A source that fails says so in its own section, rather than passing for one with nothing to show. */
@OptIn(ExperimentalTestApi::class)
class SearchSourceErrorsTest {

    private val routes = mapOf<String, (com.sun.net.httpserver.HttpExchange) -> String>(
        "/api/v1/admin/search" to { _ -> """{"error":"database is on fire"}""" },
        "/api/v1/admin/video-metadata/providers" to { _ ->
            """[{"provider_type":"tmdb","enabled":true,"priority":1,"capabilities":["movie_search","tv_search"]}]"""
        },
        "/api/v1/admin/video-metadata/search/movies" to { _ -> """{"error":"upstream timed out"}""" },
        "/api/v1/admin/video-metadata/search/tv" to { _ -> """{"error":"TV search is switched off"}""" },
    )
    private val codes = mapOf(
        "/api/v1/admin/search" to 500,
        "/api/v1/admin/video-metadata/search/movies" to 502,
        "/api/v1/admin/video-metadata/search/tv" to 400,
    )

    private fun DesktopComposeUiTest.showSearch(apiUrl: String) {
        val api = KobblerApi(HttpClient(), apiUrl, "token")
        setContent {
            KobappTheme(formFactor = FormFactor.TV) {
                SearchOverlay(
                    api = api,
                    scope = SearchScope.All,
                    scopes = SearchScope.entries - SearchScope.LiveTv - SearchScope.Iptv,
                    onScopeChange = {},
                    query = rememberTextFieldState("dune"),
                    onDismiss = {},
                    onResultClick = {},
                    formFactor = FormFactor.TV,
                    autoFocusQuery = false,
                )
            }
        }
    }

    private fun DesktopComposeUiTest.awaitText(text: String) =
        waitUntil(text, timeoutMillis = UiTimeoutMs) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun DesktopComposeUiTest.shows(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `each failing source says why in its own section`() = runUiTest(width = 1280, height = 900) {
        StubServer(routes, codes).use { stub ->
            showSearch(stub.url)
            awaitText("TMDB didn't answer")
            awaitText("TV search is switched off")
            awaitText("Search isn't responding. Try again in a moment.")
            assertTrue(shows("Discover · Movies"))
            assertTrue(shows("Discover · TV Shows"))
            assertTrue(!shows("No results"), "failures were passed off as an empty search")
        }
    }

    @Test
    fun `a server out of reach is not blamed on the providers`() = runUiTest(width = 1280, height = 900) {
        val dead = StubServer(emptyMap()).use { it.url }
        showSearch(dead)
        awaitText("Discover · TV Shows")
        waitForIdle()
        assertEquals(3, onAllNodesWithText("Couldn't reach the server.", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertTrue(!shows("No results"))
    }
}
