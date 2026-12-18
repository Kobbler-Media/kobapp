package dev.kobbler.app.data

import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class ShowAutoWantRouteTest {
    @Test
    fun `setting how much of a show to want posts only the mode`() {
        StubServer(mapOf("/api/v1/admin/tv/shows/s1/auto-want" to { _ -> "" })).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            runBlocking { api.setShowAutoWant("s1", "fill_gaps") }
            assertEquals("""{"auto_want_mode":"fill_gaps"}""", stub.requestBodies["/api/v1/admin/tv/shows/s1/auto-want"])
        }
    }

    @Test
    fun `the wanted list asks for shows that want something`() {
        var query: String? = null
        val routes = mapOf(
            "/api/v1/admin/tv/shows" to { exchange: com.sun.net.httpserver.HttpExchange ->
                query = exchange.requestURI.query
                """{"items":[{"id":"s1","title":"Show"}]}"""
            },
        )
        StubServer(routes).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            val shows = runBlocking { api.getWantedItems() }.filter { it.mediaType == "tv_show" }
            assertEquals("wanting=true", query)
            assertEquals(listOf("wanted"), shows.map { it.wantStatus })
        }
    }
}
