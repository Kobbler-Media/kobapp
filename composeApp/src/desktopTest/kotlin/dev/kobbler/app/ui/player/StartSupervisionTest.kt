package dev.kobbler.app.ui.player

import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.data.KobblerApi
import io.ktor.client.HttpClient
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import dev.kobbler.kobplayer.DiscStart
import dev.kobbler.kobplayer.PlayerState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * What a start is allowed to cost, and how quickly a lost one is called.
 *
 * A locally stored file that is direct-played has nothing to prepare — no transcode to
 * spin up, no first segment to wait for — so a spinner over one is already a fault by the
 * time it is worth looking at. And everything that can go wrong on the server is known
 * there the moment it happens, so waiting out a budget to discover it is the slowest
 * possible way to find out.
 */
class StartSupervisionTest {

    private fun statusRoute(body: String) = mapOf(
        "/api/v1/admin/playback/sessions/s1/status" to { _: HttpExchange -> body },
    )

    private fun watching(method: String? = null) = GlobalPlayerState().apply {
        mediaType = "movie"
        mediaId = "mov-1"
        sessionId = "s1"
        sessionMethod = method
        title = "Project Hail Mary"
        isStarting = true
    }

    private fun stalled() = FakePlayer().apply {
        playStalls = true
        durationMs.value = 9_444_000
    }

    @Test
    fun `a local file gets a far shorter budget than a transcode`() {
        val gps = GlobalPlayerState()
        assertTrue(
            gps.startBudgetMs("direct_play") < gps.startBudgetMs("video_transcode"),
            "a direct-played file is being given a transcode's patience",
        )
        assertEquals(
            LIVE_START_BUDGET_MS,
            GlobalPlayerState().apply { isLive = true }.startBudgetMs("direct_play"),
            "a tuner was held to a local file's budget",
        )
    }

    /** libbluray reads the disc's file system, index and every playlist before the first frame. */
    @Test
    fun `a disc image gets longer than a file to open`() {
        val gps = GlobalPlayerState().apply {
            streamSession = dev.kobbler.app.data.KobblerApi.StreamSession(url = "u", sessionId = "s", discPlaylist = 800)
        }
        assertEquals(DISC_START_BUDGET_MS, gps.startBudgetMs("direct_play"))
        assertTrue(DISC_START_BUDGET_MS > DIRECT_START_BUDGET_MS)
    }

    /** The disc's own program boots before anything shows: over 15 s on a slow phone, and quiet for stretches of it. */
    @Test
    fun `a disc booting its menus is not restarted while it does`() = runTest {
        val player = stalled()
        val routes = timeline(
            0L to { now -> status("ready", feed(served = 1_000, idleMs = now)) },
            player = player, playsAtMs = 30_000,
        )
        StubServer(routes).use { stub ->
            val gps = watching(method = "direct_play").apply { discStart = DiscStart.Menus }
            assertEquals(StartOutcome.Playing, gps.superviseStart(player, KobblerApi(HttpClient(), stub.url, "token"), probeIntervalMs = 50))
        }
    }

    @Test
    fun `a disc whose menus never come is still called`() = runTest {
        StubServer(timeline(0L to { now -> status("ready", feed(served = 1_000, idleMs = now)) })).use { stub ->
            val gps = watching(method = "direct_play").apply { discStart = DiscStart.Menus }
            assertIs<StartOutcome.Stalled>(gps.superviseStart(stalled(), KobblerApi(HttpClient(), stub.url, "token"), probeIntervalMs = 50))
        }
    }

    /** The server already knows. Asking is one request; timing out is the whole budget. */
    @Test
    fun `a session the server has failed is called immediately`() = runTest {
        val body = """{"session_id":"s1","state":"failed","method":"video_transcode",
            "is_live":false,"error":"transcode_exited","source_readable":true,
            "message":"The transcode process exited before producing anything"}"""
        StubServer(statusRoute(body)).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")

            val outcome = watching().superviseStart(stalled(), api, probeIntervalMs = 50)

            assertIs<StartOutcome.Broken>(outcome)
            assertTrue(
                outcome.cause.message?.contains("exited before producing") == true,
                "the server said why and it was thrown away: ${outcome.cause.message}",
            )
            assertTrue(
                testScheduler.currentTime < DIRECT_START_BUDGET_MS,
                "waited ${testScheduler.currentTime}ms for something the server had already answered",
            )
        }
    }

    @Test
    fun `a session the server has forgotten is called immediately`() = runTest {
        StubServer(emptyMap()).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            val outcome = watching().superviseStart(stalled(), api, probeIntervalMs = 50)
            assertIs<StartOutcome.Broken>(outcome)
            assertTrue(testScheduler.currentTime < DIRECT_START_BUDGET_MS)
        }
    }

    /**
     * The answer for a session the app has already moved on from says nothing about the
     * one it is starting now. Read as a death, it tore down a healthy start and reconnected.
     */
    @Test
    fun `a session replaced while it was being asked about is not called lost`() = runTest {
        val gps = watching()
        val healthy = """{"session_id":"s2","state":"ready","method":"direct_play",
            "is_live":false,"source_readable":true}"""
        val routes = mapOf(
            "/api/v1/admin/playback/sessions/s1/status" to { _: HttpExchange ->
                gps.sessionId = "s2"
                "{}"
            },
            "/api/v1/admin/playback/sessions/s2/status" to { _: HttpExchange -> healthy },
        )
        StubServer(routes, codes = mapOf("/api/v1/admin/playback/sessions/s1/status" to 404)).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")

            val outcome = gps.superviseStart(stalled(), api, probeIntervalMs = 50)

            assertIs<StartOutcome.Stalled>(outcome)
        }
    }

    /**
     * A stream the server says it is still building is a wait, and the server enforces
     * its own end to it. Only the ceiling stops this one.
     */
    @Test
    fun `a preparing session is waited out to the ceiling`() = runTest {
        val body = """{"session_id":"s1","state":"preparing","method":"video_transcode",
            "is_live":false,"source_readable":true,"transcode_running":true,"segments_ready":0}"""
        StubServer(statusRoute(body)).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")

            val outcome = watching().superviseStart(stalled(), api, probeIntervalMs = 50)

            assertIs<StartOutcome.Stalled>(outcome)
            assertTrue(
                testScheduler.currentTime >= START_CEILING_MS,
                "gave up after ${testScheduler.currentTime}ms on a transcode the server said was coming",
            )
        }
    }

    /**
     * The other half of that: a session the server calls healthy which still has not
     * produced a picture is the client's call, and it makes it on its own budget.
     */
    @Test
    fun `a ready session that never plays is called on its own budget`() = runTest {
        val body = """{"session_id":"s1","state":"ready","method":"video_transcode",
            "is_live":false,"source_readable":true,"transcode_running":true,"segments_ready":8}"""
        StubServer(statusRoute(body)).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")

            val outcome = watching().superviseStart(stalled(), api, probeIntervalMs = 50)

            assertIs<StartOutcome.Stalled>(outcome)
            assertTrue(
                testScheduler.currentTime < START_CEILING_MS,
                "waited the whole ceiling out on a session the server called ready",
            )
        }
    }

    /**
     * The budget the session was created with, not the one a probe has yet to confirm —
     * a local file must not be given a transcode's patience while the first probe flies.
     */
    @Test
    fun `a direct-played file gives up on its own budget`() = runTest {
        val body = """{"session_id":"s1","state":"ready","method":"direct_play",
            "is_live":false,"source_readable":true}"""
        StubServer(statusRoute(body)).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")

            val outcome = watching(method = "direct_play")
                .superviseStart(stalled(), api, probeIntervalMs = 50)

            assertIs<StartOutcome.Stalled>(outcome)
            assertTrue(
                testScheduler.currentTime < TRANSCODE_START_BUDGET_MS,
                "a local file sat in a spinner for ${testScheduler.currentTime}ms",
            )
        }
    }

    /**
     * A playback already showing its failure owes no second verdict: the start a player
     * error ended kept waiting out its budget and replaced the dialog with a timeout.
     */
    @Test
    fun `a start whose playback has already failed is abandoned without a verdict`() = runTest {
        val gps = watching(method = "direct_play")
        val routes = mapOf(
            "/api/v1/admin/playback/sessions/s1/status" to { _: HttpExchange ->
                gps.failWith(IllegalStateException("Stream stopped at 0s of 1366s"))
                status("preparing")
            },
        )
        StubServer(routes).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            assertEquals(StartOutcome.Abandoned, gps.superviseStart(stalled(), api, probeIntervalMs = 50))
        }
    }

    @Test
    fun `a start replaced by a newer one is abandoned rather than judged on the old clock`() = runTest {
        val gps = watching(method = "direct_play")
        val player = stalled()
        val routes = mapOf(
            "/api/v1/admin/playback/sessions/s1/status" to { _: HttpExchange ->
                gps.playUnmuted(player)
                status("preparing")
            },
        )
        StubServer(routes).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            assertEquals(StartOutcome.Abandoned, gps.superviseStart(player, api, probeIntervalMs = 50))
        }
    }

    /**
     * Leaving the player stops it but used to leave this wait running to the ceiling,
     * which then raised "Nothing played within 45s" over whatever screen came next.
     */
    @Test
    fun `a start the viewer walked away from is abandoned rather than called lost`() = runTest {
        val gps = watching()
        val player = stalled()
        val routes = mapOf(
            "/api/v1/admin/playback/sessions/s1/status" to { _: HttpExchange ->
                status("preparing")
            },
        )
        StubServer(routes).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            val supervised = backgroundScope.async { gps.superviseStart(player, api, probeIntervalMs = 50) }
            testScheduler.advanceTimeBy(1_000)
            gps.stop(player, api, backgroundScope)
            assertEquals(StartOutcome.Abandoned, supervised.await())
            assertTrue(
                testScheduler.currentTime < START_CEILING_MS,
                "a stopped start was waited out to the ceiling",
            )
        }
    }

    /** An unreachable server is not a dead session. */
    @Test
    fun `a probe that cannot be delivered is not a verdict`() = runTest {
        val api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token")

        val outcome = watching(method = "direct_play")
            .superviseStart(stalled(), api, probeIntervalMs = 50)

        assertIs<StartOutcome.Stalled>(outcome, "read a failed request as a failed session")
    }

    @Test
    fun `a stream that plays is left alone`() = runTest {
        StubServer(emptyMap()).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            val player = FakePlayer().apply { durationMs.value = 9_444_000 }
            player.play()

            assertEquals(
                StartOutcome.Playing,
                watching().superviseStart(player, api, probeIntervalMs = 50),
            )
        }
    }

    private fun status(state: String, feed: String? = null) =
        """{"session_id":"s1","state":"$state","method":"direct_play","is_live":false,"source_readable":true""" +
            (feed?.let { ""","feed":$it""" } ?: "") + "}"

    private fun feed(served: Long, idleMs: Long?, downloadBps: Long = 0, downloaded: Long = 0) =
        """{"requests_open":1,"bytes_served":$served,"idle_ms":${idleMs ?: "null"},"source":"remote",""" +
            """"downloaded_bytes":$downloaded,"total_bytes":909281669,"download_bps":$downloadBps}"""

    /**
     * Driven by the probes rather than by scheduled coroutines: virtual time leaps ahead
     * while a probe is out on a real socket, so anything scheduled would fire mid-request.
     */
    private fun TestScope.timeline(
        vararg phases: Pair<Long, (Long) -> String>,
        player: FakePlayer? = null,
        playsAtMs: Long = Long.MAX_VALUE,
    ) = mapOf(
        "/api/v1/admin/playback/sessions/s1/status" to { _: HttpExchange ->
            val now = testScheduler.currentTime
            if (player != null && now >= playsAtMs) {
                player.isPlaying.value = true
                player.state.value = PlayerState.PLAYING
            }
            phases.last { now >= it.first }.second(now)
        },
    )

    /**
     * The incident: the server spent 5.5s getting the first bytes while it called the
     * session preparing, and the six-second budget had been running the whole time. The
     * file was healthy and the bytes were flowing when the start was called lost.
     */
    @Test
    fun `a start whose bytes are flowing is not called lost because the server was slow to begin`() = runTest {
        val player = stalled()
        val routes = timeline(
            0L to { _ -> status("preparing") },
            5_500L to { now -> status("ready", feed(served = (now - 5_500) * 2_000, idleMs = 200)) },
            player = player, playsAtMs = 14_000,
        )
        StubServer(routes).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")

            val outcome = watching(method = "direct_play").superviseStart(player, api, probeIntervalMs = 50)

            assertEquals(StartOutcome.Playing, outcome)
        }
    }

    /** No feed to read: the budget still only starts once the server stops preparing. */
    @Test
    fun `the budget runs from when the session became ready, not from the press`() = runTest {
        val player = stalled()
        val routes = timeline(
            0L to { _ -> status("preparing") },
            5_500L to { _ -> status("ready") },
            player = player, playsAtMs = 10_000,
        )
        StubServer(routes).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")

            val outcome = watching(method = "direct_play").superviseStart(player, api, probeIntervalMs = 50)

            assertEquals(StartOutcome.Playing, outcome)
        }
    }

    @Test
    fun `a feed that goes quiet is called lost long before the ceiling`() = runTest {
        StubServer(timeline(0L to { now -> status("ready", feed(served = 1_000, idleMs = now)) })).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")

            val outcome = watching(method = "direct_play").superviseStart(stalled(), api, probeIntervalMs = 50)

            assertIs<StartOutcome.Stalled>(outcome)
            assertTrue(testScheduler.currentTime in FEED_IDLE_STALL_MS..<START_CEILING_MS, "called at ${testScheduler.currentTime}ms")
        }
    }

    @Test
    fun `a player that never asks for the stream is called on the direct budget`() = runTest {
        StubServer(statusRoute(status("ready", feed(served = 0, idleMs = null)))).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")

            val outcome = watching(method = "video_transcode").superviseStart(stalled(), api, probeIntervalMs = 50)

            assertIs<StartOutcome.Stalled>(outcome)
            assertTrue(testScheduler.currentTime < TRANSCODE_START_BUDGET_MS, "called at ${testScheduler.currentTime}ms")
        }
    }

    @Test
    fun `a stall while the server is still downloading says the source is healthy`() = runTest {
        val routes = timeline(0L to { now ->
            status("ready", feed(served = 1_000, idleMs = now, downloadBps = 30_000_000, downloaded = now * 30_000))
        })
        StubServer(routes).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")

            val outcome = watching(method = "direct_play").superviseStart(stalled(), api, probeIntervalMs = 50)

            assertIs<StartOutcome.Stalled>(outcome)
            assertTrue(outcome.sourceHealthy, "a source still downloading was blamed")
        }
    }

    @Test
    fun `a start is marked slow once it has been slow for a moment`() = runTest {
        val gps = watching(method = "direct_play")
        val seen = java.util.concurrent.CopyOnWriteArrayList<StartWait?>()
        val player = stalled()
        val routes = timeline(
            0L to { _ -> seen += gps.startWait; status("ready", feed(served = 24_000_000, idleMs = 100)) },
            player = player, playsAtMs = 5_000,
        )
        StubServer(routes).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")

            gps.superviseStart(player, api, probeIntervalMs = 50)

            assertEquals(null, seen.first(), "marked slow before the start was slow")
            assertTrue(StartWait.Slow in seen, "never marked slow: $seen")
            assertEquals(null, gps.startWait, "left the mark up after the start")
        }
    }
}
