package dev.kobbler.app.ui.detail

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.runBlocking

/** A film whose file is a Blu-ray image can start from its disc's own menus. */
@OptIn(ExperimentalTestApi::class)
class MovieDiscMenuTest {

    private fun page(fields: String, check: DesktopComposeUiTest.(started: () -> Int) -> Unit) = runUiTest(width = 1280, height = 800) {
        StubServer(mapOf("/api/v1/admin/movies/m1" to { _: HttpExchange -> """{"id":"m1","title":"Film","year":2020$fields}""" })).use { stub ->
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
            waitForIdle()
            check { started }
        }
    }

    @Test
    fun `the page of a film on a disc image offers the disc's menus`() = page(""","is_in_library":true,"is_disc_image":true""") { started ->
        performAction("Disc menu")
        assertEquals(1, started())
    }

    @Test
    fun `no other film offers them, nor one whose server does not say`() = listOf(
        ""","is_in_library":true,"is_disc_image":false""",
        ""","is_in_library":true""",
        ""","is_in_library":false,"is_disc_image":true""",
    ).forEach { fields -> page(fields) { openOverflowIfAny(); assertFalse(rowHas("Disc menu"), fields) } }
}
