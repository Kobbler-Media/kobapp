package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.components.holdOk
import dev.kobbler.app.ui.components.pressOkInMenu
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import io.ktor.client.HttpClient
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Wanted items are searched, unwanted and cancelled one at a time or many at once. */
@OptIn(ExperimentalTestApi::class)
class WantedBulkTest {
    private val items = """{"items":[
        {"kind":"tv_season","id":"s2","title":"Dark","art_url":null,"want_status":"wanted","has_file":false,"updated_at":"2026-12-18T00:00:00Z","show_id":"show1","season_identifier":"2","is_special":false,"episodes":3,"season_episodes":10},
        {"kind":"movie","id":"m1","title":"Heat","art_url":null,"want_status":"wanted","has_file":true,"updated_at":"2026-12-17T00:00:00Z","year":1995},
        {"kind":"movie","id":"m2","title":"Alien","art_url":null,"want_status":"downloading","has_file":false,"updated_at":"2026-12-16T00:00:00Z","year":1979},
        {"kind":"book","id":"b1","title":"Dune","art_url":null,"want_status":"wanted","has_file":false,"updated_at":"2026-12-15T00:00:00Z","author":"Frank Herbert"}
    ]}"""
    private val bulkBodies = CopyOnWriteArrayList<String>()

    private var server: StubServer? = null

    private val bulk: (HttpExchange) -> String = { ex ->
        val body = server!!.requestBodies.getValue(ex.requestURI.path)
        bulkBodies += body
        val ids = Regex(""""kind":"([a-z_]+)","id":"([a-z0-9]+)"""").findAll(body).map { it.groupValues[1] to it.groupValues[2] }.toList()
        val results = ids.joinToString(",") { (kind, id) ->
            if (id == "b1") """{"kind":"$kind","id":"$id","outcome":"failed","error":"Kobload error"}"""
            else """{"kind":"$kind","id":"$id","outcome":"done"}"""
        }
        val failed = ids.count { it.second == "b1" }
        """{"done":${ids.size - failed},"skipped":0,"failed":$failed,"results":[$results]}"""
    }

    private fun wanted(formFactor: FormFactor, width: Int = 1280, test: DesktopComposeUiTest.() -> Unit) = runUiTest(width = width, height = 1200) {
        DataCache.clear()
        StubServer(mapOf("/api/v1/admin/wanted/items" to { _ -> items }, "/api/v1/admin/wanted/bulk" to bulk)).use { stub ->
            server = stub
            setContent {
                FocusScopeHost(id = "wanted", store = FocusScopeStore()) {
                    KobappTheme(formFactor = formFactor) {
                        WantedScreen(KobblerApi(HttpClient(), stub.url, "token"), formFactor = formFactor, tab = mutableStateOf(WantedTab.Wanted))
                    }
                }
            }
            waitUntil(timeoutMillis = UiTimeoutMs) { has("Heat") }
            test()
        }
    }

    private fun DesktopComposeUiTest.has(text: String) = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun DesktopComposeUiTest.tap(text: String) {
        onAllNodes(hasText(text) or hasContentDescription(text)).onFirst().performClick()
        waitForIdle()
    }

    private fun DesktopComposeUiTest.awaitBulk(count: Int = 1) =
        waitUntil(timeoutMillis = UiTimeoutMs) { bulkBodies.size >= count }

    private fun card(title: String) = hasText(title) and SemanticsMatcher.keyIsDefined(SemanticsActions.RequestFocus)

    @Test
    fun `seasons are listed one by one and a wanted copy of something owned reads as an upgrade`() = wanted(FormFactor.Desktop) {
        assertTrue(has("Season 2 · 3 of 10 episodes"))
        assertTrue(has("Upgrade"))
    }

    @Test
    fun `unwanting a selection asks first and names the titles that failed`() = wanted(FormFactor.Desktop) {
        tap("Select")
        tap("Heat")
        tap("Dune")
        tap("Unwant")
        assertTrue(bulkBodies.isEmpty(), "unwanted without asking")
        tap("Stop looking")
        awaitBulk()
        assertEquals("""{"action":"unwant","items":[{"kind":"movie","id":"m1"},{"kind":"book","id":"b1"}]}""", bulkBodies.single())
        waitUntil(timeoutMillis = UiTimeoutMs) { has("Failed: Dune (Kobload error)") }
    }

    @Test
    fun `the buttons of a selection are one size and stand on one line`() {
        for ((formFactor, width) in listOf(FormFactor.Phone to 412, FormFactor.Desktop to 1280, FormFactor.TV to 960)) wanted(formFactor, width) {
            tap("Select")
            fun bounds(label: String) = onNode(hasText(label) and hasClickAction()).getUnclippedBoundsInRoot()
            val phone = formFactor == FormFactor.Phone
            val row = (if (phone) listOf("Done", "Select all", "More") else listOf("Search now", "Done", "Select all", "Unwant", "Cancel downloads")).map(::bounds)
            assertEquals(1, row.map { it.top to it.bottom }.toSet().size, "$formFactor: $row")
            assertEquals(row.first().height, bounds("Search now").height, "$formFactor")
            if (phone) assertTrue(row.maxOf { it.width } - row.minOf { it.width } <= 1.dp, "$formFactor: $row")
        }
    }

    @Test
    fun `cancel sends only the selected items that are downloading`() = wanted(FormFactor.Desktop) {
        tap("Select")
        tap("Select all")
        tap("Cancel downloads")
        tap("Cancel 1 download")
        awaitBulk()
        assertEquals("""{"action":"cancel","items":[{"kind":"movie","id":"m2"}]}""", bulkBodies.single())
    }

    @Test
    fun `a long press offers search for that item alone`() = wanted(FormFactor.Phone) {
        onNode(card("Dark")).performTouchInput { longClick() }
        waitForIdle()
        tap("Search now")
        awaitBulk()
        assertEquals("""{"action":"search","items":[{"kind":"tv_season","id":"s2"}]}""", bulkBodies.single())
    }

    @Test
    fun `starting and ending a selection keeps the remote on the bar`() = wanted(FormFactor.TV) {
        for ((press, lands) in listOf("Select" to "Done", "Done" to "Select")) {
            onNode(hasText(press) or hasContentDescription(press)).performSemanticsAction(SemanticsActions.RequestFocus)
            onRoot().performKeyInput { pressKey(Key.Enter) }
            mainClock.advanceTimeBy(500)
            waitForIdle()
            onNodeWithText(lands).assertIsFocused()
        }
    }

    @Test
    fun `holding OK on a remote opens the same menu`() = wanted(FormFactor.TV) {
        holdOk(onNode(card("Heat")))
        pressOkInMenu()
        awaitBulk()
        assertEquals("""{"action":"search","items":[{"kind":"movie","id":"m1"}]}""", bulkBodies.single())
    }
}
