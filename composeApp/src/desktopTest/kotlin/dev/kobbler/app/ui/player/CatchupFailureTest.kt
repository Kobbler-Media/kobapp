package dev.kobbler.app.ui.player

import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.ui.dashboard.livetv.GuideShow
import io.ktor.client.HttpClient
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val Tune = "/api/v1/admin/iptv/sessions"
private const val Catchup = "/api/v1/admin/iptv/catchup"
private const val Provider = "http://provider.test/timeshift.ts"
private const val Source = "\"source_id\":\"s2\""

/** The server hands out an archive address without trying it, so whether it plays is only found out by the player. */
class CatchupFailureTest {

    private val now = Clock.System.now()
    private val channel = IptvChannel(id = "iptv-1", name = "TNT Sports 2", iconUrl = null, category = null, language = null, country = null)

    private class Watch(val gps: GlobalPlayerState, val player: FakePlayer, val api: KobblerApi, val asked: List<String>, val stub: StubServer) {
        fun count(path: String) = asked.count { it == path }

        suspend fun until(what: String, done: () -> Boolean) = try {
            withTimeout(15_000) { while (!done()) delay(10) }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw AssertionError("never $what: ${gps.mediaType}, asked $asked, error ${gps.loadingError}", e)
        }

        fun assertLiveInstead(archiveAsked: Int) {
            assertEquals(archiveAsked, count(Catchup))
            assertNull(gps.loadingError)
            assertTrue(player.loadedUrl!!.endsWith("/iptv.ts"))
            assertTrue(Source in stub.requestBodies.getValue(Catchup) && Source in stub.requestBodies.getValue(Tune), "${stub.requestBodies}")
        }
    }

    private fun startedOver(opens: Boolean, archiveCode: (asked: Int) -> Int = { 200 }, check: suspend Watch.() -> Unit) = runBlocking {
        val asked = CopyOnWriteArrayList<String>()
        fun answer(path: String, body: String): Pair<String, (HttpExchange) -> String> = path to { asked += path; body }
        StubServer(
            mapOf(
                answer(Tune, """{"session_id":"i1","direct_url":"/iptv.ts","source_count":3,"source":{"id":"s2"},"has_catchup":true}"""),
                answer(Catchup, """{"session_id":"c1","direct_url":"$Provider"}"""),
            ),
            codeFor = { path, _ -> if (path == Catchup) archiveCode(asked.count { it == Catchup } + 1) else null },
        ).use { stub ->
            withContext(Dispatchers.Main) {
                val gps = GlobalPlayerState()
                val player = FakePlayer().apply { clockReportMs = 60_000 }
                val watch = Watch(gps, player, KobblerApi(HttpClient(), stub.url, "token"), asked, stub)
                val watching = launch { gps.watchPlayback(player, watch.api) }
                startIptvWatch(channel, player, gps, watch.api, CoroutineScope(Dispatchers.Main))
                watch.until("live") { player.isPlaying.value && !gps.isPreparing }
                if (!opens) player.failsToOpen = { it == Provider }
                startOverIptv(GuideShow("epg-1", "Match of the Day", now - 20.minutes, now + 40.minutes), player, gps, watch.api)
                watch.until("started over") { watch.count(Catchup) > 0 }
                watch.check()
                watching.cancelAndJoin()
            }
        }
    }

    @Test
    fun `an archive the player can't open is tried twice and then plays live`() = startedOver(opens = false) {
        until("back to live") { gps.playerNote != null && gps.mediaType == "iptv" && player.isPlaying.value }
        assertEquals("This programme can't be started over, so it's playing live.", gps.playerNote)
        assertLiveInstead(archiveAsked = 2)
    }

    @Test
    fun `an archive that never starts goes the same way`() = startedOver(opens = true) {
        until("opened") { player.loadedUrl == Provider && !gps.isPreparing }
        repeat(2) { gps.recoverPlayback(player, api, StartStall("nothing played", sourceHealthy = false)) }
        until("back to live") { gps.playerNote != null }
        assertEquals("iptv", gps.mediaType)
        assertLiveInstead(archiveAsked = 2)
    }

    @Test
    fun `a retry the server refuses is not waited for`() = startedOver(opens = false, archiveCode = { if (it > 1) 500 else 200 }) {
        until("back to live") { gps.playerNote != null }
        assertEquals("iptv", gps.mediaType)
        assertLiveInstead(archiveAsked = 2)
    }

    @Test
    fun `one that had been playing is reopened where it was, on the same stream`() = startedOver(opens = true) {
        until("opened") { player.loadedUrl == Provider && !gps.isPreparing }
        player.positionReported.value = true
        delay(50)
        repeat(3) { attempt ->
            player.currentMs.value = 90_000
            player.error.value = RuntimeException("lost $attempt")
            until("reopened") { count(Catchup) == attempt + 2 && !gps.isRecovering && player.error.value == null }
            assertEquals(CatchupType, gps.mediaType)
            assertEquals(90, player.loadedSource?.startTimeSec)
        }
        assertTrue(Source in stub.requestBodies.getValue(Catchup))
        assertEquals(1, count(Tune))
    }
}
