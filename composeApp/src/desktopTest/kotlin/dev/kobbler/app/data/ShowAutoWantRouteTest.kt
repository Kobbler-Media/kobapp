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
}
