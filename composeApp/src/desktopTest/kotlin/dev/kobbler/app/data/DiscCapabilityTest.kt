package dev.kobbler.app.data

import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A player that opens Blu-ray images says so when it plays; a download never asks for a whole disc. */
class DiscCapabilityTest {

    private val sessions = "/api/v1/admin/playback/sessions"

    private fun StubServer.sentDiscFormats(): Any? =
        (Json.parseToJsonElement(requestBodies.getValue(sessions)).jsonObject["capabilities"] as JsonObject)["disc_formats"]

    @Test
    fun `playing asks for disc images the player opens, downloading asks for none`() = runTest {
        StubServer(mapOf(sessions to { _: HttpExchange -> "{}" })).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token", discFormats = { listOf("bluray") })

            runCatching { api.getMovieStreamSession("m1") }
            assertEquals(JsonArray(listOf(JsonPrimitive("bluray"))), stub.sentDiscFormats())

            runCatching { api.createDownloadSession("movie", "m1") }
            assertTrue(stub.sentDiscFormats().let { it == null || it == JsonArray(emptyList()) })
        }
    }
}
