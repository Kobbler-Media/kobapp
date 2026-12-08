package dev.kobbler.app.ui.detail

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.MovieExtra
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals

/** A movie from a disc lists what else the disc holds, and each one plays. */
@OptIn(ExperimentalTestApi::class)
class MovieExtrasTest {

    private val extras = """[
        {"file_id":"f1","disc_playlist":250,"kind":"deleted_scene","name":"The Diner","duration_seconds":61.5},
        {"file_id":"f1","disc_playlist":300,"kind":"trailer","duration_seconds":150}
    ]"""

    @Test
    fun `the movie page plays an extra from its disc`() = runUiTest(width = 1280, height = 800) {
        StubServer(mapOf("/api/v1/admin/movies/m1/extras" to { _: HttpExchange -> extras })).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            var played: MovieExtra? = null
            setContent {
                KobappTheme(formFactor = FormFactor.Desktop) {
                    MovieDetailScreen(
                        movie = Movie(id = "m1", title = "Film", year = 2020, posterUrl = "", filePath = "/m/film.iso"),
                        api = api, formFactor = FormFactor.Desktop, onBack = {}, onPlay = {}, onWatchedChanged = {},
                        onPlayExtra = { played = it },
                    )
                }
            }
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithTextCount("The Diner") > 0 }
            onNodeWithText("Trailer").performScrollTo()
            onNodeWithText("The Diner").performScrollTo().performClick()
            assertEquals(250, played?.discPlaylist)
        }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.onAllNodesWithTextCount(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size
}
