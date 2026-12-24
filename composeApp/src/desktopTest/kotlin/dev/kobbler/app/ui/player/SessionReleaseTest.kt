package dev.kobbler.app.ui.player

import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LiveChannel
import io.ktor.client.HttpClient
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

private const val Sessions = "/api/v1/admin/playback/sessions"
private const val Tunes = "/api/v1/admin/livetv/sessions"
private const val IptvTunes = "/api/v1/admin/iptv/sessions"

/** A tuner, or the one connection a provider allows, belongs to nobody the moment its player is done with it. */
class SessionReleaseTest {

    private val iptv = IptvChannel(id = "iptv-1", name = "TNT Sports 2", iconUrl = null, category = null, language = null, country = null)
    private val tuner = LiveChannel(
        id = "chan-b", name = "Channel B", lcn = null, callsign = null, logoUrl = null, network = null, region = null, kind = null, hd = false,
        enabled = true, favourite = false, muxLabel = null, typeLabel = null, hasGuide = true, guideEntryCount = 0, videoCodec = null, audioCodec = null, signalQuality = null,
    )

    private val ok: (HttpExchange) -> String = { "{}" }
    private val routes = mapOf(
        Tunes to { _: HttpExchange -> """{"session_id":"new-live","channel_id":"chan-b","direct_url":"/live.ts"}""" },
        "$Tunes/old-live/channel" to { _: HttpExchange -> """{"session_id":"old-live","channel_id":"chan-b","direct_url":"/live.ts"}""" },
        IptvTunes to { _: HttpExchange -> """{"session_id":"new-iptv","direct_url":"/iptv.ts"}""" },
        "/api/v1/admin/livetv/recordings/rec-1" to { _: HttpExchange -> """{"id":"rec-1","channel_id":"chan-b","title":"Taskmaster","status":"completed"}""" },
        "$Tunes/new-live" to ok, "$Tunes/old-live" to ok, "$Sessions/new-iptv" to ok, "$Sessions/old-title" to ok,
    )

    private fun held(title: String? = null, live: String? = null) = GlobalPlayerState().apply {
        mediaType = if (live != null) "livetv" else "iptv"
        mediaId = "chan-a"
        sessionId = title
        liveSessionId = live
        isLive = true
        isMiniPlayer = true
    }

    private suspend fun StubServer.asked(path: String) = withTimeoutOrNull(5_000) { while (path !in requestBodies) delay(10) } != null

    private class Start(val name: String, val held: GlobalPlayerState, val closes: String, val go: suspend CoroutineScope.(KobblerApi, GlobalPlayerState, FakePlayer) -> Unit)

    @Test
    fun `starting something else gives back what was on`() {
        val starts = listOf(
            Start("an antenna channel over IPTV", held(title = "old-title"), "$Sessions/old-title") { api, gps, player -> startLiveWatch(tuner, player, gps, api, this) },
            Start("an antenna channel over another", held(live = "old-live"), "$Tunes/old-live") { api, gps, player -> startLiveWatch(tuner, player, gps, api, this) },
            Start("IPTV over an antenna channel", held(live = "old-live"), "$Tunes/old-live") { api, gps, player -> startIptvWatch(iptv, player, gps, api, this) },
            Start("a recording over IPTV", held(title = "old-title"), "$Sessions/old-title") { api, gps, player -> startRecordingPlayback(api.getLiveRecording("rec-1"), player, gps, api, this) },
            Start("a film over an antenna channel", held(live = "old-live"), "$Tunes/old-live") { api, gps, player ->
                gps.load(
                    player = player, api = api, type = "movie", id = "film", streamUrl = "${api.apiUrl}/film.mkv", newSessionId = "film-1",
                    newTitle = "Film", newSubtitle = null, newPosterUrl = null, newLogoUrl = null, destination = null,
                )
            },
        )
        val left = starts.filterNot { start ->
            StubServer(routes).use { stub ->
                runBlocking {
                    start.go(this, KobblerApi(HttpClient(), stub.url, "token"), start.held, FakePlayer())
                    stub.asked(start.closes)
                }
            }
        }
        assertEquals(emptyList(), left.map { it.name }, "still held on the server")
    }

    @Test
    fun `a tune that lands after the player was closed is given back`() {
        val tunes = listOf(
            Start("antenna", GlobalPlayerState(), "$Tunes/new-live") { api, gps, player -> startLiveWatch(tuner, player, gps, api, this) },
            Start("IPTV", GlobalPlayerState(), "$Sessions/new-iptv") { api, gps, player -> startIptvWatch(iptv, player, gps, api, this) },
            Start("a channel change with no tuner held", held(), "$Tunes/new-live") { api, gps, player -> switchLiveChannel(tuner, player, gps, api) },
        )
        val left = tunes.filterNot { tune ->
            val opening = CountDownLatch(1)
            val slow = listOf(Tunes, IptvTunes).associateWith { path -> { exchange: HttpExchange -> opening.await(10, TimeUnit.SECONDS); routes.getValue(path)(exchange) } }
            StubServer(routes + slow).use { stub ->
                runBlocking {
                    val api = KobblerApi(HttpClient(), stub.url, "token")
                    val player = FakePlayer()
                    launch(Dispatchers.IO) { tune.go(this, api, tune.held, player) }
                    withTimeout(10_000) { while (stub.requestBodies.keys.none { it == Tunes || it == IptvTunes }) delay(10) }
                    tune.held.stop(player, api, this)
                    opening.countDown()
                    stub.asked(tune.closes)
                }
            }
        }
        assertEquals(emptyList(), left.map { it.name }, "still held on the server")
    }

    @Test
    fun `changing channel keeps the tuner it is changing`() {
        StubServer(routes).use { stub ->
            runBlocking {
                val gps = held(live = "old-live")
                switchLiveChannel(tuner, FakePlayer(), gps, KobblerApi(HttpClient(), stub.url, "token"))
                delay(200)
                assertEquals("old-live", gps.liveSessionId)
                assertTrue("$Tunes/old-live" !in stub.requestBodies, "the tuner in use was given back")
            }
        }
    }
}
