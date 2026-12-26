package dev.kobbler.app.ui.player

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Movie
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import io.ktor.client.HttpClient
import java.util.concurrent.CountDownLatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.launch

/** A disc runs its own programs before it draws anything, which can take many seconds. */
@OptIn(ExperimentalTestApi::class)
class DiscLoadingTest {

    @Test
    fun `the film's name and a word about the disc stand in from the press to its first picture`() {
        val answer = CountDownLatch(1)
        val routes = mapOf("/api/v1/admin/playback/sessions" to { _: HttpExchange ->
            answer.await()
            """{"session_id":"s1","direct_url":"http://127.0.0.1:1/direct","method":"direct_play","duration_seconds":5400,"disc":{"format":"bluray","playlist":800}}"""
        })
        StubServer(routes).use { stub ->
            runUiTest(width = 960, height = 600) {
                val state = GlobalPlayerState()
                val player = FakePlayer()
                setContent {
                    LaunchedEffect(Unit) { state.watchDiscForFilm(player) }
                    if (state.isFullscreen) ScenePlayer(Scene.Film, state, stub.url, FormFactor.TV, player)
                }
                fun shown(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
                state.teardownScope.launch { state.playDiscMenus(player, KobblerApi(HttpClient(), stub.url, "token"), Movie(id = "m1", title = "Dino Film", year = 2026, posterUrl = "")) }

                waitUntil(timeoutMillis = UiTimeoutMs) { shown("Loading the disc…") }
                assertTrue(shown("Dino Film"))
                assertEquals(emptyList(), player.calls.filter { it == "load" })

                answer.countDown()
                waitUntil(timeoutMillis = UiTimeoutMs) { "play" in player.calls }
                mainClock.advanceTimeBy(1_000)
                assertTrue(shown("Loading the disc…"), "playing is not yet a picture")

                player.positionReported.value = true
                waitUntil(timeoutMillis = UiTimeoutMs) { !shown("Loading the disc…") }
            }
        }
    }
}
