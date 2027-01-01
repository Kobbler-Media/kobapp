package dev.kobbler.app.ui.detail

import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.player.StreamOutlook
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onChildren
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** One line at any width: as many named actions as fit, in order, and More only for what does not. */
@OptIn(ExperimentalTestApi::class)
class DetailActionRowFitTest {

    private val names = listOf("Watched", "Save all episodes offline", "Add to watchlist", "Want", "Keep", "Kids", "Rewatch from the start")
    private val actions = listOf(RowAction("lead", "Rewatch", Lucide.Play, {}, detail = "S1 E1")) +
        names.map { RowAction(it, it, Lucide.Download, {}) }

    private class Natural(val lead: Dp, val actions: List<Dp>, val more: Dp)

    @Test
    fun `a wide row fills one line and overflows only what does not fit, at every width`() = runUiTest(width = 2400, height = 400) {
        var rowWidth by mutableStateOf(2000.dp)
        setContent {
            KobappTheme(formFactor = FormFactor.Desktop) {
                Box(Modifier.width(rowWidth).testTag("row")) {
                    DetailActionRow(actions = actions, accent = Color.Red, wide = true)
                }
            }
        }
        waitForIdle()
        assertEquals(0, onAllNodesWithContentDescription("More").fetchSemanticsNodes().size, "everything fits at 2000dp")
        val lead = onNodeWithText("Rewatch").width()
        val widths = names.map { onNodeWithContentDescription(it).width() }
        rowWidth = 300.dp
        waitForIdle()
        val natural = Natural(lead, widths, onNodeWithContentDescription("More").width())

        for (w in 120..1000 step 20) {
            rowWidth = w.dp
            waitForIdle()
            checkRow(w.dp, natural)
        }
    }

    @Test
    fun `a phone's lead takes the width, with the rest captioned on one line under it`() = runUiTest(width = 1000, height = 400) {
        var rowWidth by mutableStateOf(320.dp)
        setContent {
            KobappTheme(formFactor = FormFactor.Phone) {
                Box(Modifier.width(rowWidth).testTag("row")) { DetailActionRow(actions = actions, accent = Color.Red, wide = false) }
            }
        }
        for (w in 320..600 step 20) {
            rowWidth = w.dp
            waitForIdle()
            val row = onNodeWithTag("row").getBoundsInRoot()
            val lead = onNodeWithTag("row").onChildren().onFirst().getBoundsInRoot()
            assertTrue(lead.right >= row.right - 0.5.dp, "${w}dp: the lead stops at ${lead.right}")
            val shown = names.filter { onAllNodesWithContentDescription(it).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(names.take(shown.size), shown, "${w}dp: actions out of order")
            val more = onAllNodesWithContentDescription("More").fetchSemanticsNodes().isNotEmpty()
            assertEquals(shown.size < names.size, more, "${w}dp: More")
            val under = (shown + listOfNotNull("More".takeIf { more })).map { onNodeWithContentDescription(it).getBoundsInRoot() }
            assertTrue(under.size >= 3 && under.map { it.top }.distinct().size == 1, "${w}dp: not one line: $under")
            assertTrue(under.all { it.top >= lead.bottom - 0.5.dp && it.right <= row.right + 0.5.dp }, "${w}dp: $under under $lead")
        }
    }

    @Test
    fun `what is kept in More stays there however wide the row`() {
        for (wide in listOf(true, false)) runUiTest(width = 2400, height = 400) {
            setContent {
                KobappTheme(formFactor = FormFactor.Desktop) {
                    Box(Modifier.width(2000.dp)) {
                        DetailActionRow(listOf(actions[0], RowAction("rate", "Rate", Lucide.Download, {}, tucked = true), actions[1]), accent = Color.Red, wide = wide)
                    }
                }
            }
            waitForIdle()
            assertEquals(0, onAllNodesWithContentDescription("Rate").fetchSemanticsNodes().size, "wide $wide")
            onNodeWithContentDescription(names[0]).assertExists()
            onNodeWithContentDescription("More").performClick()
            waitForIdle()
            onNodeWithText("Rate").assertExists()
        }
    }

    @Test
    fun `how far in the viewer is stands under the lead on a phone and centred under a wide row`() {
        for (wide in listOf(true, false)) runUiTest(width = 1200, height = 400) {
            setContent {
                KobappTheme(formFactor = if (wide) FormFactor.Desktop else FormFactor.Phone) {
                    Box(Modifier.width(if (wide) 1000.dp else 376.dp).testTag("row")) {
                        DetailActionRow(listOf(actions[0].copy(progress = 0.4f)) + actions.slice(1..2), accent = Color.Red, wide = wide)
                    }
                }
            }
            waitForIdle()
            val bar = onNodeWithTag(LeadProgressTag, useUnmergedTree = true).getBoundsInRoot()
            val lead = onNodeWithText("Rewatch").getBoundsInRoot()
            val last = onNodeWithContentDescription(names[1]).getBoundsInRoot()
            val middle = (bar.left + bar.right) / 2
            assertTrue(bar.top > lead.bottom, "wide $wide: $bar is not under $lead")
            if (wide) {
                assertEquals((lead.left + last.right).value / 2, middle.value, 2f, "not in the middle of the buttons")
                assertTrue(bar.right - bar.left <= 180.dp)
            } else {
                assertEquals(188f, middle.value, 2f, "not in the middle of the page")
                assertTrue(bar.bottom < last.top, "$bar is not above the captioned icons at $last")
            }
        }
    }

    @Test
    fun `a row names two beside its lead when wide and stands three under it on a phone, whatever else there is`() {
        val keys = { wide: Boolean, hasFile: Boolean ->
            val all = listOf("play", "watched", "rate", "download", "trailer", "watchlist", "want").map { RowAction(it, it, Lucide.Download, {}) }
            all.inTitleRow(wide, hasFile).filterNot { it.tucked }.map { it.key }
        }
        assertEquals(listOf("play", "trailer", "watchlist"), keys(true, true))
        assertEquals(listOf("play", "want", "watchlist"), keys(true, false))
        assertEquals(listOf("play", "trailer", "watchlist", "download"), keys(false, true))
        assertEquals(listOf("play", "want", "watchlist", "trailer"), keys(false, false))
    }

    @Test
    fun `on a phone what stands out beside a lead with nothing to do is as wide as it`() = runUiTest(width = 400, height = 400) {
        val waiting = waitingAction("play", StreamOutlook.None)!!
        val want = RowAction("wanting", "Want it", Lucide.Download, {}, prominent = true)
        setContent {
            KobappTheme(formFactor = FormFactor.Phone) {
                Box(Modifier.width(376.dp).testTag("row")) { DetailActionRow(listOf(waiting, want) + actions.drop(1), accent = Color.Red, wide = false) }
            }
        }
        waitForIdle()
        val row = onNodeWithTag("row").getBoundsInRoot()
        val lead = onNodeWithText("No streams yet").getBoundsInRoot()
        val stands = onNodeWithContentDescription("Want it").getBoundsInRoot()
        assertEquals(row.right - row.left, stands.right - stands.left, "Want is not the width of the row")
        assertTrue(stands.top >= lead.bottom, "$stands is not under $lead")
        assertTrue(onNodeWithContentDescription(names[0]).getBoundsInRoot().top >= stands.bottom)
    }

    private fun DesktopComposeUiTest.checkRow(width: Dp, natural: Natural) {
        val at = "width $width"
        val shown = names.filter { onAllNodesWithContentDescription(it).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(names.take(shown.size), shown, "$at: actions out of order")
        val overflowing = onAllNodesWithContentDescription("More").fetchSemanticsNodes().isNotEmpty()
        assertEquals(shown.size < names.size, overflowing, "$at: More shown=$overflowing with ${shown.size} of ${names.size} actions")

        val gap = 12.dp
        fun fits(count: Int): Boolean {
            val more = if (count < names.size) gap + natural.more else 0.dp
            val actions = natural.actions.take(count).fold(0.dp) { sum, w -> sum + w + gap }
            return natural.lead + actions + more <= width + 0.5.dp
        }
        val expected = (names.size downTo 0).firstOrNull { fits(it) } ?: 0
        assertEquals(expected, shown.size, "$at: row holds ${shown.size} actions, room for $expected")

        val row = onNodeWithTag("row").getBoundsInRoot()
        val lead = onNodeWithText("Rewatch").getBoundsInRoot()
        val controls = listOf(lead) + shown.map { onNodeWithContentDescription(it).getBoundsInRoot() } +
            listOfNotNull(if (overflowing) onNodeWithContentDescription("More").getBoundsInRoot() else null)
        for (name in shown) {
            val c = onNodeWithContentDescription(name).getBoundsInRoot()
            assertTrue(c.right - c.left > (c.bottom - c.top) * 2, "$at: $name is a bare icon, not a named button: $c")
        }
        val middle = (lead.top + lead.bottom) / 2
        for (c in controls) {
            assertTrue((c.top + c.bottom) / 2 - middle in (-1).dp..1.dp, "$at: a control left the line: $c vs $lead")
            assertTrue(c.right <= row.right + 0.5.dp, "$at: a control runs past the row: $c vs $row")
        }
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.width(): Dp = getBoundsInRoot().let { it.right - it.left }
}
