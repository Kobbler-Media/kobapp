package dev.kobbler.app.data

import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class DiscoverDetailLogoTest {

    @Test
    fun `a discover title carries its logo from the server's art cache`() {
        val routes = mapOf<String, (HttpExchange) -> String>(
            "/api/v1/admin/discover/movie/tmdb/1" to { _ ->
                """{"media_type":"movie","provider":"tmdb","details":{"title":"Pick","logo_url":"/api/v1/discover/art?src=l"}}"""
            },
        )
        StubServer(routes).use { stub ->
            val detail = runBlocking { KobblerApi(HttpClient(), stub.url, "token").getDiscoverDetail("movie", "tmdb", "1") }
            assertEquals("${stub.url}/api/v1/discover/art?src=l", detail.logoUrl)
        }
    }
}
