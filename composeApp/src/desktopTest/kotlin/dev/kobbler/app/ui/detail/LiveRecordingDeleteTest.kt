package dev.kobbler.app.ui.detail

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** Cancelling an airing not yet recorded withdraws a want; deleting a capture is an admin's call. */
@OptIn(ExperimentalTestApi::class)
class LiveRecordingDeleteTest {

    @Test
    fun `delete is offered by role and by what is on disk`() {
        for ((status, canWant, canDelete, offered) in listOf(
            Case("scheduled", canWant = true, canDelete = false, offered = true),
            Case("completed", canWant = true, canDelete = false, offered = false),
            Case("completed", canWant = true, canDelete = true, offered = true),
            Case("scheduled", canWant = false, canDelete = false, offered = false),
        )) {
            val routes = mapOf<String, (HttpExchange) -> String>(
                "/api/v1/admin/livetv/recordings/r1" to { _ -> """{"id":"r1","title":"Recorded show","status":"$status"}""" },
            )
            StubServer(routes).use { stub ->
                val api = KobblerApi(HttpClient(), stub.url, "token", canWant = canWant, canDelete = canDelete)
                runUiTest(width = 1280, height = 800) {
                    setContent {
                        KobappTheme(formFactor = FormFactor.Desktop) {
                            LiveRecordingDetailScreen(recording = runBlocking { api.getLiveRecording("r1") }, api = api)
                        }
                    }
                    waitForIdle()
                    val shown = onAllNodesWithContentDescription("Delete recording").fetchSemanticsNodes().isNotEmpty() ||
                        onAllNodesWithText("Delete recording").fetchSemanticsNodes().isNotEmpty()
                    assertEquals(offered, shown, "$status canWant=$canWant canDelete=$canDelete")
                }
            }
        }
    }

    private data class Case(val status: String, val canWant: Boolean, val canDelete: Boolean, val offered: Boolean)
}
