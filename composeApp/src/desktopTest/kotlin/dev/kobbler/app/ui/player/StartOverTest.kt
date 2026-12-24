package dev.kobbler.app.ui.player

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.data.IptvEpgEntry
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.kobplayer.PlayerState
import io.ktor.client.HttpClient
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

private const val Tune = "/api/v1/admin/iptv/sessions"
private const val Catchup = "/api/v1/admin/iptv/catchup"
private const val Close = "/api/v1/admin/playback/sessions/i1"
private const val Provider = "http://provider.test/timeshift.ts"

/** The programme on now, from its start, out of the provider's archive. */
@OptIn(ExperimentalTestApi::class)
class StartOverTest {

    private val now = Clock.System.now()
    private val show = IptvEpgEntry("epg-1", "Match of the Day", null, (now - 20.minutes).toString(), (now + 40.minutes).toString())
    private val asked = CopyOnWriteArrayList<String>()

    private fun channel(nowPlaying: IptvEpgEntry? = show) =
        IptvChannel(id = "iptv-1", name = "TNT Sports 2", iconUrl = null, category = null, language = null, country = null, nowPlaying = nowPlaying)

    private fun answering(path: String, body: String): Pair<String, (HttpExchange) -> String> = path to { asked += path; body }

    private fun server(archive: Boolean = true, archiveCode: Int = 200) = StubServer(
        mapOf(
            answering(Tune, """{"session_id":"i1","direct_url":"/iptv.ts","source_count":3,"source":{"id":"s2","provider_name":"Trex"},"has_catchup":$archive}"""),
            answering(Catchup, """{"session_id":"c1","method":"direct_play","direct_url":"$Provider","duration_seconds":3600.0}"""),
            answering(Close, "{}"),
        ),
        codes = mapOf(Catchup to archiveCode),
    )

    private fun ComposeUiTest.watching(stub: StubServer, formFactor: FormFactor, channel: IptvChannel = channel(), canWant: Boolean = true): Pair<GlobalPlayerState, FakePlayer> {
        DataCache.clear()
        asked.clear()
        val state = GlobalPlayerState()
        val player = FakePlayer()
        startIptvWatch(channel, player, state, KobblerApi(HttpClient(), stub.url, "token"), CoroutineScope(Dispatchers.Main))
        waitUntil(timeoutMillis = UiTimeoutMs) { player.loadedUrl != null && !state.isPreparing && player.isPlaying.value }
        setContent { ScenePlayer(Scene.Iptv, state, stub.url, formFactor, player, canWant = canWant) }
        waitForIdle()
        revealControls(formFactor)
        return state to player
    }

    @AfterTest
    fun forget() = DataCache.clear()

    @Test
    fun `every screen can start the programme over and go back to live`() {
        for (formFactor in FormFactor.entries) server().use { stub ->
            runUiTest(width = 960, height = 540) {
                val (state, player) = watching(stub, formFactor)
                onNodeWithContentDescription("Start over").performClick()
                waitUntil(timeoutMillis = UiTimeoutMs) { player.loadedUrl == Provider && !state.isPreparing }
                waitForIdle()
                assertEquals(listOf(Tune, Close, Catchup), asked.toList(), "${formFactor.name}: the provider allows one connection, so live goes first")
                assertTrue("\"epg_id\":\"epg-1\"" in stub.requestBodies.getValue(Catchup) && "\"channel_id\":\"iptv-1\"" in stub.requestBodies.getValue(Catchup), stub.requestBodies.getValue(Catchup))
                assertTrue("\"source_id\":\"s2\"" in stub.requestBodies.getValue(Catchup), "the archive of the stream being watched: ${stub.requestBodies.getValue(Catchup)}")
                assertEquals("Match of the Day", state.title)
                assertEquals(false, state.isLive)

                if (onAllNodesWithContentDescription("Back to live").fetchSemanticsNodes().isEmpty()) revealControls(formFactor)
                onNodeWithContentDescription("Back to live").performClick()
                waitUntil(timeoutMillis = UiTimeoutMs) { state.mediaId == "iptv-1" && !state.isPreparing && asked.count { it == Tune } == 2 }
                assertEquals("iptv", state.mediaType)
                assertTrue("\"source_id\":\"s2\"" in stub.requestBodies.getValue(Tune), "${formFactor.name}: ${stub.requestBodies.getValue(Tune)}")
            }
        }
    }

    @Test
    fun `a programme that runs out goes back to live`() = server().use { stub ->
        runUiTest(width = 960, height = 540) {
            val (state, player) = watching(stub, FormFactor.TV)
            onNodeWithContentDescription("Start over").performClick()
            waitUntil(timeoutMillis = UiTimeoutMs) { player.loadedUrl == Provider && !state.isPreparing }
            runOnIdle { player.state.value = PlayerState.FINISHED }
            waitUntil(timeoutMillis = UiTimeoutMs) { state.mediaType == "iptv" && asked.count { it == Tune } == 2 }
        }
    }

    @Test
    fun `a provider without the programme leaves the channel on, and says so`() = server(archiveCode = 500).use { stub ->
        runUiTest(width = 960, height = 540) {
            val (state, player) = watching(stub, FormFactor.Phone)
            onNodeWithContentDescription("Start over").performClick()
            waitUntil(timeoutMillis = UiTimeoutMs) { asked.count { it == Tune } == 2 && state.playerNote != null }
            assertEquals("iptv", state.mediaType)
            assertTrue(player.loadedUrl!!.contains("/iptv.ts"))
            assertTrue("live" in state.playerNote.orEmpty(), state.playerNote)
            assertTrue("\"source_id\":\"s2\"" in stub.requestBodies.getValue(Tune), stub.requestBodies.getValue(Tune))
        }
    }

    @Test
    fun `starting over is offered only when it can work`() {
        class Case(val name: String, val archive: Boolean, val channel: IptvChannel, val canWant: Boolean)
        val cases = listOf(
            Case("no archive", archive = false, channel = channel(), canWant = true),
            Case("nothing in the guide", archive = true, channel = channel(nowPlaying = null), canWant = true),
            Case("a profile the server refuses", archive = true, channel = channel(), canWant = false),
        )
        for (case in cases) server(archive = case.archive).use { stub ->
            runUiTest(width = 960, height = 540) {
                watching(stub, FormFactor.Desktop, case.channel, case.canWant)
                onNodeWithContentDescription("Channels").assertExists()
                onNodeWithContentDescription("Start over").assertDoesNotExist()
            }
        }
    }
}
