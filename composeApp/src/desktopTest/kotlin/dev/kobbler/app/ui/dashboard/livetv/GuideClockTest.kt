package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LiveGuideChannel
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** On air is a fact about the time, not about when the guide was fetched. */
@OptIn(ExperimentalTestApi::class)
class GuideClockTest {

    private val watched = mutableListOf<String>()

    private fun model(clock: GuideClock, lineup: List<LiveGuideChannel>): GuideModel {
        val api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token")
        val scope = CoroutineScope(Dispatchers.Unconfined)
        return GuideModel(
            feed = GuideFeed(clock.now) { from, to ->
                lineup.map { row -> row.copy(entries = row.entries.filter { Instant.parse(it.endTime) > from && Instant.parse(it.startTime) < to }) }
            },
            clock = clock, follows = Follows(api, scope), recordings = GuideRecordings(api, scope) {}, favs = { emptyList() },
            details = { error("not asked for") }, onWatch = { watched += it.id }, onOpenChannel = {}, onSeriesRule = null,
        )
    }

    private fun ComposeUiTest.show(model: GuideModel, formFactor: FormFactor) {
        setContent {
            FocusScopeHost(id = "guide", store = FocusScopeStore(), restoreEnabled = false) {
                KobappTheme(formFactor = formFactor) {
                    val list = rememberLazyListState()
                    if (formFactor == FormFactor.Phone) GuidePhone(model, list, null, 18.dp, null, {}, {})
                    else GuideWide(model, list, null, 24.dp, null, {}, { _, _ -> })
                }
            }
        }
        waitUntil(timeoutMillis = UiTimeoutMs) { model.rows.isNotEmpty() }
        waitForIdle()
    }

    private val hours = LiveGuideChannel(channel("c1"), (0..7).map { entry("e$it", "Hour $it", it * 60, it * 60 + 60) })

    private fun ComposeUiTest.isShown(title: String) = onAllNodes(hasText(title)).fetchSemanticsNodes().any { it.boundsInRoot.width > 0 }

    @Test
    fun `a programme that comes on air while the guide is open becomes watchable`() = runUiTest(width = 1280, height = 720) {
        val clock = GuideClock(T0)
        show(model(clock, listOf(LiveGuideChannel(channel("c1"), listOf(entry("e1", "Starts Soon", 5, 65))))), FormFactor.TV)
        val card = { onAllNodes(hasText("Starts Soon")).onLast() }
        card().performClick()
        waitForIdle()
        assertEquals(emptyList(), watched)
        clock.now = T0 + 10.minutes
        waitForIdle()
        card().performClick()
        waitForIdle()
        assertEquals(listOf("c1"), watched)
    }

    @Test
    fun `a guide left open keeps what is on in view`() = listOf(FormFactor.Phone, FormFactor.Desktop, FormFactor.TV).forEach { ff ->
        runUiTest(width = if (ff == FormFactor.Phone) 400 else 1280, height = 720) {
            val clock = GuideClock(T0 + 10.minutes)
            show(model(clock, listOf(hours)), ff)
            assertTrue(isShown("Hour 0") && isShown("Hour 1"), "$ff opens elsewhere")
            clock.now = T0 + 310.minutes
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            assertTrue(isShown("Hour 5") && isShown("Hour 6"), "$ff stayed on what has finished")
            assertTrue(!isShown("Hour 0") && !isShown("Hour 3"), "$ff still shows what has finished")
        }
    }

    @Test
    fun `hundreds of channels compose only what is near the screen`() = runUiTest(width = 1280, height = 720) {
        val clock = GuideClock(T0)
        val lineup = (1..400).map { c -> LiveGuideChannel(channel("n$c"), (0..200).map { entry("$c.$it", "Show $c.$it", it * 16, it * 16 + 16) }) }
        show(model(clock, lineup), FormFactor.TV)
        fun composed() = onAllNodes(hasText("Show ", substring = true)).fetchSemanticsNodes().size
        assertTrue(composed() in 20..200, "${composed()} programmes are composed")
        onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(300)
        waitForIdle()
        assertTrue(composed() in 20..200, "${composed()} programmes are composed after a scroll")
    }

    @Test
    fun `awkward listings never overlap`() = runUiTest(width = 1280, height = 720) {
        val clock = GuideClock(T0 + 30.minutes)
        val long = "A Title So Very Long That Nobody Could Ever Hope To Read All Of It On One Card"
        val awkward = listOf(
            entry("a", long, 0, 50), entry("b", "Overlaps", 40, 70), entry("c", "One Minute", 70, 71), entry("d", "Six", 71, 77),
            entry("h", "Fourteen", 77, 91), entry("e", "After A Gap", 120, 121), entry("f", "No title available", 121, 180), entry("g", "Backwards", 200, 190),
        )
        show(model(clock, listOf(LiveGuideChannel(channel("c1"), awkward))), FormFactor.Desktop)
        val boxes = listOf(long, "Overlaps", "One Minute, Six and 1 more").map { title ->
            onAllNodes(hasText(title)).fetchSemanticsNodes().last().boundsInRoot
        }
        boxes.zipWithNext().forEach { (a, b) -> assertTrue(a.right <= b.left, "$a runs into $b") }
        assertTrue(!isShown("No title available") && !isShown("Backwards"))
    }
}
