package dev.kobbler.app.ui.dashboard

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.AndroidDpad
import dev.kobbler.app.ui.detail.tvshow.press
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals

/** An admin takes downloads off the list one at a time or all the finished ones at once. */
@OptIn(ExperimentalTestApi::class)
class DownloadsRemoveTest {
    private val downloads = ConcurrentHashMap(
        mapOf(
            "done1" to "imported",
            "done2" to "completed",
            "broke" to "failed",
            "review" to "needs_review",
            "live" to "downloading",
        ) + (1..30).associate { "old$it" to "imported" },
    )
    private val calls = CopyOnWriteArrayList<String>()

    private fun list(exchange: HttpExchange): String {
        val query = exchange.requestURI.query.orEmpty()
        val wanted = Regex("status=([^&]+)").find(query)?.groupValues?.get(1)?.split(',')?.toSet()
        val limit = Regex("limit=(\\d+)").find(query)?.groupValues?.get(1)?.toInt() ?: 25
        val items = downloads.entries.filter { wanted == null || it.value in wanted }.sortedBy { it.key }.take(limit)
        return items.joinToString(",", """{"items":[""", "]}") { (id, status) -> """{"id":"$id","name":"Grab $id","status":"$status"}""" }
    }

    private val routes: Map<String, (HttpExchange) -> String> =
        mapOf<String, (HttpExchange) -> String>("/api/v1/admin/downloads" to ::list) +
            downloads.keys.flatMap { id ->
                listOf(
                    "/api/v1/admin/downloads/$id" to { ex: HttpExchange -> calls += "${ex.requestMethod} $id"; downloads.remove(id); "" },
                    "/api/v1/admin/downloads/$id/cancel" to { ex: HttpExchange -> calls += "${ex.requestMethod} $id/cancel"; downloads.remove(id); "" },
                )
            }

    private fun page(canDelete: Boolean = true, formFactor: FormFactor = FormFactor.Phone, test: DesktopComposeUiTest.() -> Unit) = runUiTest(width = 1000, height = 2400) {
        StubServer(routes).use { stub ->
            setContent {
                KobappTheme(formFactor = formFactor) {
                    AndroidDpad {
                        DownloadsScreen(KobblerApi(HttpClient(), stub.url, "token", canDelete = canDelete), formFactor = formFactor, sectionSwitch = {}, onItemClick = {})
                    }
                }
            }
            waitUntil(timeoutMillis = UiTimeoutMs) { has("Grab done1") }
            test()
        }
    }

    private fun DesktopComposeUiTest.has(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `a finished download comes off the list without being cancelled`() = page {
        onAllNodesWithContentDescription("Remove Grab done1 from the list").onFirst().performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { !has("Grab done1") }
        assertEquals(listOf("DELETE done1"), calls.toList())
    }

    @Test
    fun `a running download is cancelled`() = page {
        onAllNodesWithContentDescription("Cancel Grab live").onFirst().performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { !has("Grab live") }
        assertEquals(listOf("POST live/cancel"), calls.toList())
    }

    @Test
    fun `on a remote, right from a download reaches its button`() {
        for ((title, call) in listOf("Grab live" to "POST live/cancel", "Grab done1" to "DELETE done1")) page(formFactor = FormFactor.TV) {
            onNode(hasAnyDescendant(hasText(title)) and SemanticsMatcher.keyIsDefined(SemanticsActions.RequestFocus)).requestFocus()
            press(Key.DirectionRight)
            press(Key.Enter)
            waitUntil(title, UiTimeoutMs) { calls.isNotEmpty() }
            assertEquals(listOf(call), calls.toList())
            calls.clear()
        }
    }

    @Test
    fun `a contributor cancels a running download but is not offered to remove or clear finished ones`() = page(canDelete = false) {
        assertEquals(true, onAllNodesWithContentDescription("Cancel Grab live").fetchSemanticsNodes().isNotEmpty())
        assertEquals(true, onAllNodesWithContentDescription("Remove Grab done1 from the list").fetchSemanticsNodes().isEmpty())
        assertEquals(true, onAllNodesWithText("Clear finished").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `clearing finished downloads takes every page of them and leaves the rest`() = page {
        onAllNodesWithText("Clear finished").onFirst().performClick()
        onAllNodesWithText("Clear").onFirst().performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { downloads.keys == setOf("review", "live") }
        waitUntil(timeoutMillis = UiTimeoutMs) { !has("Grab done1") }
        assertEquals(true, has("Grab live"))
        assertEquals(true, calls.all { it.startsWith("DELETE ") })
    }
}
