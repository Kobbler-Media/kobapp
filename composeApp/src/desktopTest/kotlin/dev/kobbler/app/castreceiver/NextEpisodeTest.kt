package dev.kobbler.app.castreceiver

import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.dlna.ReceiverApi
import dev.kobbler.app.ui.player.StubServer
import com.sun.net.httpserver.HttpExchange
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** The server answers 204 after a show's last episode; every caller reads that as "no next". */
class NextEpisodeTest {

    private val path = "/api/v1/admin/tv/episodes/ep-1/next"
    private val next = """{"episode_id":"ep-2","title":"Two","season_identifier":"1","episode_identifier":"2","show_title":"Show"}"""

    private fun callers(url: String): List<Pair<String, suspend () -> String?>> = listOf(
        "sender api" to { KobblerApi(HttpClient(), url, "token").nextEpisode("ep-1")?.episodeId },
        "dlna receiver api" to { ReceiverApi(HttpClient(), url, "token").nextEpisode("ep-1")?.episodeId },
    )

    @Test
    fun `each caller reads 204 as no next episode and 200 as the next one`() = runBlocking {
        for ((code, body, expected) in listOf(Triple(204, "", null), Triple(200, next, "ep-2"))) {
            StubServer(mapOf(path to { _: HttpExchange -> body }), codes = mapOf(path to code)).use { server ->
                for ((name, call) in callers(server.url)) {
                    assertEquals(expected, call(), "$name on $code")
                }
            }
        }
    }
}
