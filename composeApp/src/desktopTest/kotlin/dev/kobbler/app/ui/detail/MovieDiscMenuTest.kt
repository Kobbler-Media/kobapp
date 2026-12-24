package dev.kobbler.app.ui.detail

import androidx.compose.ui.test.ExperimentalTestApi
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** A film whose file is a Blu-ray image can start from its disc's own menus. */
@OptIn(ExperimentalTestApi::class)
class MovieDiscMenuTest {

    private fun stub(files: String) = StubServer(
        mapOf(
            "/api/v1/admin/movies/m1" to { _: HttpExchange -> """{"id":"m1","title":"Film","year":2020,"is_in_library":true}""" },
            "/api/v1/admin/movies/m1/files" to { _: HttpExchange -> files },
        ),
    )

    private fun file(name: String, available: Boolean = true) =
        """{"id":"$name","file_path":"/m/$name","format":"x","available":$available}"""

    @Test
    fun `the movie page offers the disc's menus`() = runUiTest(width = 1280, height = 800) {
        stub("[${file("film.iso")}]").use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            val movie = runBlocking { api.getMovie("m1") }
            var started = 0
            setContent {
                KobappTheme(formFactor = FormFactor.Desktop) {
                    MovieDetailScreen(
                        movie = movie, api = api, formFactor = FormFactor.Desktop, onBack = {}, onPlay = {}, onWatchedChanged = {},
                        onPlayDiscMenus = { started++ },
                    )
                }
            }
            performAction("Disc menu")
            assertEquals(1, started)
        }
    }

    @Test
    fun `only the file that plays counts as the disc`() = runTest {
        val cases = listOf(
            "[${file("film.iso")}]" to true,
            "[${file("Film.ISO")}]" to true,
            "[${file("film.mkv")},${file("film.iso")}]" to false,
            "[${file("film.mkv", available = false)},${file("film.iso")}]" to true,
            "[]" to false,
        )
        for ((files, disc) in cases) stub(files).use {
            assertEquals(disc, KobblerApi(HttpClient(), it.url, "token").playsDiscImage("m1"), files)
        }
    }
}
