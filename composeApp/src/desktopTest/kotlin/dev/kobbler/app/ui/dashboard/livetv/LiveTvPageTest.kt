package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.player.StubServer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The Live TV page is for scanning the channels and picking something. Every screen says what is
 * on and what is next; a later time is a picker away, and followed shows come first.
 */
@OptIn(ExperimentalTestApi::class)
class LiveTvPageTest {

    private fun everywhere(routes: Routes = LiveTvStub.routes, check: DesktopComposeUiTest.(FormFactor, LiveTvOutcome, StubServer) -> Unit) {
        val failures = FormFactor.entries.mapNotNull { ff ->
            runCatching { liveTvPage(ff, routes) { outcome, stub -> check(ff, outcome, stub) } }
                .exceptionOrNull()?.let { "$ff: ${it.message?.lineSequence()?.first()}" }
        }
        assertEquals(emptyList(), failures)
    }

    private fun DesktopComposeUiTest.press(text: String) {
        onAllNodesWithText(text).onLast().performClick()
        waitForIdle()
    }

    private fun DesktopComposeUiTest.open(title: String) {
        card(title).performTouchInput { longClick() }
        waitForIdle()
    }

    private fun DesktopComposeUiTest.waitForBody(stub: StubServer, path: String, vararg parts: String) =
        waitUntil("$path was sent ${parts.toList()}", UiTimeoutMs) { stub.requestBodies["/api/v1/admin/livetv/$path"]?.let { body -> parts.all { it in body } } == true }

    @Test
    fun `on a phone held sideways the sheet has its picture beside the words and its buttons in view`() {
        val guide = "/api/v1/admin/livetv/guide"
        val pictured: Routes = LiveTvStub.routes + (guide to { ex ->
            LiveTvStub.routes.getValue(guide)(ex).replace("\"title\":\"Morning News\"", "\"title\":\"Morning News\",\"image_url\":\"http://127.0.0.1:1/x.jpg\",\"synopsis\":\"${"What happened overnight. ".repeat(14)}\"")
        })
        fun sheet(size: Pair<Int, Int>, check: (title: DpRect, watch: DpRect) -> Unit) = liveTvPage(FormFactor.Phone, pictured, size = size) { _, _ ->
            open("Morning News")
            check(card("Morning News").getUnclippedBoundsInRoot(), onNodeWithText("Watch").getUnclippedBoundsInRoot())
        }
        for (size in listOf(640 to 360, 780 to 360, 915 to 412)) sheet(size) { title, watch ->
            assertTrue(title.left > 150.dp && watch.bottom <= size.second.dp && watch.height >= 36.dp, "$size: title from ${title.left}, Watch is $watch")
        }
        sheet(400 to 820) { title, watch -> assertTrue(title.left == 18.dp && watch.top > title.bottom, "upright: title from ${title.left}, Watch from ${watch.top}") }
    }

    @Test
    fun `the header is the three tabs and no search field`() = everywhere { _, _, _ ->
        listOf("Guide", "Channels", "Recordings").forEach { assertTrue(has(it), "no '$it' tab") }
        assertTrue(onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty(), "Live TV has a text field")
    }

    @Test
    fun `each channel says what is on and what is next, listed or not`() = everywhere { _, _, _ ->
        listOf("Morning News", "Midday Movie", "Kids Show", "Quiz Hour", "Bluey, Peppa and 1 more", NoListings).forEach {
            assertTrue(has(it), "'$it' is not in the guide")
        }
    }

    @Test
    fun `picking what is on starts watching it`() = everywhere { ff, outcome, _ ->
        card("Kids Show").performClick()
        waitForIdle()
        if (ff == FormFactor.Phone) press("Watch")
        assertEquals(listOf("c2"), outcome.watched)
    }

    @Test
    fun `a channel with no listings can still be watched`() = everywhere { _, outcome, _ ->
        card(NoListings).performClick()
        waitForIdle()
        assertEquals(listOf("c4"), outcome.watched)
    }

    @Test
    fun `what is usually watched around now fills out the favourites`() = everywhere { _, _, _ ->
        waitFor("The Block")
    }

    @Test
    fun `followed shows come before the learned ones`() {
        val airing = """{"follow_id":"f1","source":"tuner","title":"Quiz Hour","subtitle":null,"start_time":"${LiveTvStub.now}","end_time":"${LiveTvStub.now}","live":false,
            "channel":{"id":"c2","name":"Nine","logo_url":null},"entry_id":"g4"}""".replaceFirst("\"end_time\":\"${LiveTvStub.now}\"", "\"end_time\":null")
        everywhere(LiveTvStub.routes + ("/api/v1/admin/livetv/follows/airings" to { _ -> """{"items":[$airing]}""" })) { _, _, _ ->
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Quiz Hour").fetchSemanticsNodes().size == 2 && has("The Block") }
            val followed = onAllNodesWithText("Quiz Hour").fetchSemanticsNodes().minBy { it.boundsInRoot.top }
            val learned = onAllNodesWithText("The Block").fetchSemanticsNodes().single()
            assertTrue(followed.boundsInRoot.left < learned.boundsInRoot.left, "a guess is shown ahead of a followed show")
        }
    }

    @Test
    fun `a later time is picked, and what is on then can be recorded or its channel opened`() = everywhere { _, outcome, stub ->
        onNodeWithContentDescription("Pick a time").performClick()
        waitForIdle()
        onNodeWithText("Tomorrow").performClick()
        onNodeWithText("20:00").performClick()
        waitFor("Late Film")
        waitForIdle()

        card("Late Film").performClick()
        waitForIdle()
        assertEquals(emptyList(), outcome.watched, "a programme that has not started was played")
        press("Record")
        waitForBody(stub, "recordings", "g5")
        waitFor("Cancel recording")
        press("Channel")
        assertEquals(listOf("c1"), outcome.opened)
    }

    @Test
    fun `recording and following act on one show inside a run`() = everywhere { _, _, stub ->
        open("Bluey, Peppa and 1 more")
        onNodeWithContentDescription("Record Peppa").performClick()
        waitForBody(stub, "recordings", "s2")
        onNodeWithContentDescription("Follow Peppa").performClick()
        waitForBody(stub, "follows", "Peppa", "title")
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Bluey").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(!has("Record"), "the run as a whole can be recorded")
    }

    @Test
    fun `the channels tab still lists and finds channels`() = everywhere { _, _, _ ->
        press("Channels")
        waitFor("Seven")
        waitFor("Nine")
    }
}
