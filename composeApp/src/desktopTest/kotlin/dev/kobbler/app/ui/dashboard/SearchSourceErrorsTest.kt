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

/** A source that fails says so by name, rather than passing for one with nothing to show. */
@OptIn(ExperimentalTestApi::class)
class SearchSourceErrorsTest {

    private val routes = mapOf<String, (com.sun.net.httpserver.HttpExchange) -> String>(
        WallPath to { _ -> """{"error":"database is on fire"}""" },
        "/api/v1/admin/video-metadata/providers" to { _ ->
            """[{"provider_type":"tmdb","enabled":true,"priority":1,"capabilities":["movie_search","tv_search"]}]"""
        },
        "/api/v1/admin/video-metadata/search/movies" to { _ -> """{"error":"upstream timed out"}""" },
        "/api/v1/admin/video-metadata/search/tv" to { _ -> """{"error":"TV search is switched off"}""" },
    )
    private val codes = mapOf(
        WallPath to 500,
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
        waitUntil(text, timeoutMillis = UiTimeoutMs) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun DesktopComposeUiTest.shows(text: String) = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `each failing source says why`() = runUiTest(width = 1280, height = 900) {
        StubServer(routes, codes).use { stub ->
            showSearch(stub.url)
            awaitText("More films and shows: TMDB didn't answer\nTV search is switched off")
            awaitText("Library: Search isn't responding. Try again in a moment.")
            assertTrue(!shows("Nothing found"), "failures were passed off as an empty search")
        }
    }

    @Test
    fun `a server out of reach is not blamed on the providers`() = runUiTest(width = 1280, height = 900) {
        val dead = StubServer(emptyMap()).use { it.url }
        showSearch(dead)
        listOf("Library", "More films and shows", "More books").forEach { awaitText("$it: Couldn't reach the server.") }
        assertTrue(!shows("Nothing found"))
    }
}
