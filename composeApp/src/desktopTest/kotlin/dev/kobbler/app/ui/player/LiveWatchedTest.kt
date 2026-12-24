package dev.kobbler.app.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.runUiTest
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val Watched = "/api/v1/admin/livetv/watch-events"

@OptIn(ExperimentalTestApi::class)
class LiveWatchedTest {

    private val time = TestTimeSource()

    private fun ComposeUiTest.watching(stub: StubServer, player: FakePlayer): GlobalPlayerState {
        val state = sceneState(Scene.Tuner).apply { liveNowGuideId = "g1"; liveTimeshift = false }
        val api = KobblerApi(HttpClient(), stub.url, "token")
        setContent { ReportLiveWatching(state, api, player, time) }
        waitForIdle()
        return state
    }

    @Test
    fun `what was watched is reported when the programme, the channel or the player ends`() {
        val ends: Map<String, GlobalPlayerState.() -> Unit> = mapOf(
            "programme" to { liveNowGuideId = "g2" },
            "channel" to { live.tuned(live.previous!!) },
            "player" to { live.ended() },
        )
        for ((name, end) in ends) StubServer(mapOf(Watched to { _ -> "" })).use { stub ->
            runUiTest {
                val player = FakePlayer().apply { isPlaying.value = true }
                val state = watching(stub, player)
                time += 40.seconds
                runOnIdle { player.isPlaying.value = false }
                waitForIdle()
                time += 60.seconds
                runOnIdle { state.end() }
                waitUntil(timeoutMillis = UiTimeoutMs) { Watched in stub.requestBodies }
                val body = stub.requestBodies.getValue(Watched)
                for (part in listOf(""""channel_id":"c20"""", """"guide_id":"g1"""", """"watched_secs":40""", """"source":"live"""")) assertTrue(part in body, "$name: $body")
            }
        }
    }

    @Test
    fun `a channel passed over is not one watched`() = StubServer(mapOf(Watched to { _ -> "" })).use { stub ->
        runUiTest {
            val state = watching(stub, FakePlayer().apply { isPlaying.value = true })
            time += 4.seconds
            runOnIdle { state.live.ended() }
            waitForIdle()
            Thread.sleep(300)
            assertFalse(Watched in stub.requestBodies)
        }
    }

    @Test
    fun `the app going gives back its sessions`() {
        val held = listOf("/api/v1/admin/playback/sessions/sess-1", "/api/v1/admin/livetv/sessions/live-1")
        StubServer(held.associateWith { { _ -> "{}" } }).use { stub ->
            runUiTest {
                var up by mutableStateOf(true)
                val state = sceneState(Scene.Tuner)
                val api = KobblerApi(HttpClient(), stub.url, "token")
                setContent { if (up) ReleaseSessionsOnLeave(state, api) }
                waitForIdle()
                assertEquals(emptyMap(), stub.requestBodies)
                runOnIdle { up = false }
                waitUntil(timeoutMillis = UiTimeoutMs) { held.all { it in stub.requestBodies } }
            }
        }
    }
}
