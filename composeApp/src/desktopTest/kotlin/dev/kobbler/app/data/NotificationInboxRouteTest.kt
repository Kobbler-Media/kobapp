package dev.kobbler.app.data

import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals

class NotificationInboxRouteTest {
    @Test
    fun `deleting one and clearing read are DELETEs on the inbox`() {
        val calls = CopyOnWriteArrayList<String>()
        val routes = mapOf<String, (com.sun.net.httpserver.HttpExchange) -> String>(
            "/api/v1/admin/notifications/inbox/n1" to { ex -> calls += "${ex.requestMethod} ${ex.requestURI.path}"; "" },
            "/api/v1/admin/notifications/inbox/read" to { ex -> calls += "${ex.requestMethod} ${ex.requestURI.path}"; """{"deleted":4}""" },
        )
        StubServer(routes).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            runBlocking { api.deleteNotification("n1") }
            val cleared = runBlocking { api.clearReadNotifications() }
            assertEquals(4, cleared)
            assertEquals(
                listOf("DELETE /api/v1/admin/notifications/inbox/n1", "DELETE /api/v1/admin/notifications/inbox/read"),
                calls.toList(),
            )
        }
    }
}
