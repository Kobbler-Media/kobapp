package dev.kobbler.app.ui.dashboard

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class HomeStreamMarkTest {

    private fun item(id: String, inLibrary: Boolean) =
        """{"media_type":"movie","media_id":"$id","title":"Film $id","link":"/movies/$id","progress_percent":40,"is_in_library":$inLibrary}"""

    @Test
    fun `up next cards that stream are marked`() {
        val pages = listOf("home", "movies").flatMap { page -> listOf(FormFactor.Phone to 412, FormFactor.TV to 1280).map { Triple(page, it.first, it.second) } }
        for ((page, formFactor, width) in pages) for (firstInLibrary in listOf(true, false)) runUiTest(width = width, height = 900) {
            val discover = """{"watch_next":[${item("a", firstInLibrary)},${item("b", !firstInLibrary)}],"recently_added":[],"sections":[]}"""
            StubServer(mapOf("/api/v1/admin/discover" to { _ -> discover }, "/api/v1/admin/dashboard" to { _ -> "{}" }, "/api/v1/admin/movies" to { _ -> """{"items":[]}""" })).use { stub ->
                DataCache.clear()
                val api = KobblerApi(HttpClient(), stub.url, "token")
                setContent {
                    KobappTheme(formFactor = formFactor) {
                        if (page == "home") HomeScreen(api = api, formFactor = formFactor) else MoviesScreen(api = api, formFactor = formFactor, onMovieClick = {})
                    }
                }
                waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Film b").fetchSemanticsNodes().isNotEmpty() }
                val marks = onAllNodesWithContentDescription("Streams from the internet", useUnmergedTree = true).fetchSemanticsNodes().size
                assertEquals(1, marks, "$page on $formFactor, first in library: $firstInLibrary")
            }
        }
    }
}
