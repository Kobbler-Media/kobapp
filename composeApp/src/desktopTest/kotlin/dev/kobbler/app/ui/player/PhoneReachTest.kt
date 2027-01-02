package dev.kobbler.app.ui.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.ui.components.DataCache
import kotlin.test.Test
import kotlin.test.assertEquals

private const val OptionLimit = 120f
private const val SaveLimit = 200f

/**
 * How far the thumb goes from a button it has just pressed: from the button's centre to the nearest
 * point 24dp inside what it wants next.
 */
@OptIn(ExperimentalTestApi::class)
class PhoneReachTest {

    private class Screen(val width: Int, val height: Int) {
        val tablet = height >= 600
        val close = if (tablet) 200f else 160f
        val inUse = if (tablet) 230f else 200f
        val findClose = if (tablet) 300f else 160f
        override fun toString() = "${width}x$height"
    }

    private val screens = listOf(Screen(640, 360), Screen(780, 360), Screen(844, 390), Screen(915, 412), Screen(960, 600))
    private val problems = mutableListOf<String>()

    private fun everywhere(scenes: List<Scene> = Scene.entries, check: DesktopComposeUiTest.(String, Screen, Scene) -> Unit) {
        StubServer(SceneRoutes).use { stub ->
            for (scene in scenes) for (screen in screens) {
                DataCache.clear()
                val state = sceneState(scene)
                runUiTest(width = screen.width, height = screen.height) {
                    setContent { ScenePlayer(scene, state, stub.url, FormFactor.Phone) }
                    waitForIdle()
                    revealControls(FormFactor.Phone)
                    check("$scene $screen", screen, scene)
                }
            }
        }
        DataCache.clear()
        assertEquals(emptyList(), problems)
    }

    private fun reach(from: Rect, to: Rect): Float {
        fun near(at: Float, low: Float, high: Float) = if (low > high) (low + high) / 2 else at.coerceIn(low, high)
        val point = Offset(near(from.center.x, to.left + 24, to.right - 24), near(from.center.y, to.top + 24, to.bottom - 24))
        return (point - from.center).getDistance()
    }

    private fun within(limit: Float, what: String, from: Rect, to: Rect) {
        val far = reach(from, to)
        if (far > limit) problems += "$what: ${far.toInt()}dp, over ${limit.toInt()}dp"
    }

    private val SemanticsNode.name: String
        get() = (config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() } + config.getOrElse(SemanticsProperties.Text) { emptyList() }.map { it.text }).joinToString(" ")

    private fun DesktopComposeUiTest.presses(): Map<String, Rect> =
        onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { it.boundsInRoot.width > 0 && it.boundsInRoot.height > 0 }.associate { it.name to it.boundsInRoot }

    /** As laid out: the last row of a menu that scrolls is cut by its edge. */
    private fun DesktopComposeUiTest.heights(): Map<String, Int> = onAllNodes(hasClickAction()).fetchSemanticsNodes().associate { it.name to it.size.height }

    private fun DesktopComposeUiTest.bounds(name: String) = onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot

    private fun DesktopComposeUiTest.settle() {
        mainClock.advanceTimeBy(500)
        waitForIdle()
    }

    private val menus = listOf("Subtitles and sound", "Speed and picture", "Picture", "Chapters", "More")

    @Test
    fun `a menu opens at the button that was pressed, and the row under it stays where it was`() = everywhere { where, screen, _ ->
        val row = presses()
        for (menu in menus.filter { it in row }) {
            val pressed = row.getValue(menu)
            onNodeWithContentDescription(menu).performClick()
            settle()
            val open = presses()
            val options = open.filterKeys { it !in row }
            if (options.isEmpty()) problems += "$where $menu: nothing opened"
            else within(OptionLimit, "$where $menu, nearest option", pressed, options.values.minBy { reach(pressed, it) })
            // Chapters run the width of the screen, not up from their button.
            if (menu != "Chapters") for (used in onAllNodes(isSelected()).fetchSemanticsNodes()) within(screen.inUse, "$where $menu, in use '${used.name}'", pressed, used.boundsInRoot)
            for (name in listOf("Subtitles and sound", "Speed and picture", "Picture", "Chapters", "More", "Channels", "Episodes", "Play/Pause")) {
                if (name in row && open[name] != row[name]) problems += "$where $menu: $name moved from ${row[name]} to ${open[name]}"
            }
            listOf("Fill", "Off").firstOrNull { it in options }?.let { choice ->
                onNode(hasClickAction() and hasText(choice)).performClick()
                settle()
                val after = presses()
                if (choice !in after) problems += "$where $menu: choosing $choice closed it"
                for ((name, at) in row) if (name in open && after[name] != at) problems += "$where $menu: choosing $choice moved $name"
            }
            for ((name, height) in heights()) if (name in options && height < 47.5f) problems += "$where $menu: '$name' is only ${height}dp tall"
            onNodeWithContentDescription(menu).performClick()
            settle()
            if (presses().keys.any { it in options }) problems += "$where $menu: pressing it again did not close it"
        }
    }

    @Test
    fun `every button of the row is a full target inside equal margins`() = everywhere { where, screen, _ ->
        val all = presses().filterKeys { it.isNotEmpty() }
        for ((name, at) in all) {
            if (at.width < 47.5f || at.height < 47.5f) problems += "$where: '$name' is ${at.width}x${at.height}"
        }
        val row = all.filterValues { it.center.y > screen.height - 60 }
        val left = row.minOf { it.value.left }
        val right = screen.width - row.maxOf { it.value.right }
        if (kotlin.math.abs(left - right) > 1f) problems += "$where: margins $left and $right"
    }

    @Test
    fun `a list opens with the thumb on it, and closes from where the thumb is`() = everywhere(listOf(Scene.Episode, Scene.Tuner, Scene.Iptv)) { where, screen, scene ->
        val opens = if (scene.live) "Channels" to "Close channels" else "Episodes" to "Close episodes"
        val pressed = bounds(opens.first)
        val before = presses().keys
        onNodeWithContentDescription(opens.first).performClick()
        settle()
        val rows = presses().filterKeys { (if (scene.live) "Programme" else "part") in it && it !in before }
        within(OptionLimit, "$where, nearest row", pressed, rows.values.minBy { reach(pressed, it) })
        within(screen.inUse, "$where, the one playing", pressed, onNode(hasClickAction() and hasText("Watching", substring = true, ignoreCase = true)).fetchSemanticsNode().boundsInRoot)
        within(screen.close, "$where, close", pressed, bounds(opens.second))
        onNodeWithContentDescription(opens.second).performClick()
        settle()
        if (rows.keys.any { it in presses() }) problems += "$where: close left the list up"
    }

    @Test
    fun `switching stream on iptv is under the same thumb`() = everywhere(listOf(Scene.Iptv)) { where, screen, _ ->
        val pressed = bounds("Switch stream")
        onNodeWithContentDescription("Switch stream").performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodes(hasText("feed", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        settle()
        val rows = presses().filterKeys { "feed" in it }
        within(OptionLimit, "$where, nearest stream", pressed, rows.values.minBy { reach(pressed, it) })
        within(screen.inUse, "$where, the one playing", pressed, rows.entries.first { "Playing now" in it.key }.value)
        within(screen.close, "$where, close", pressed, bounds("Close streams"))
    }

    @Test
    fun `find subtitles closes from beside where it was opened`() = everywhere(listOf(Scene.Episode, Scene.Film)) { where, screen, _ ->
        onNodeWithContentDescription("Subtitles and sound").performClick()
        settle()
        val pressed = onNodeWithText("Find more").fetchSemanticsNode().boundsInRoot
        onNodeWithText("Find more").performClick()
        settle()
        within(screen.findClose, "$where, close", pressed, bounds("Close subtitle search"))
    }

    @Test
    fun `the skip editor saves from beside where an end is set`() = everywhere(listOf(Scene.Episode, Scene.Film, Scene.Recording)) { where, _, scene ->
        onNodeWithContentDescription("More").performClick()
        settle()
        onNode(hasClickAction() and hasText(if (scene == Scene.Recording) "Edit ad breaks" else "Edit skip points")).performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodes(hasText("Set here")).fetchSemanticsNodes().isNotEmpty() }
        settle()
        within(SaveLimit, "$where, save", onNodeWithText("Set here").fetchSemanticsNode().boundsInRoot, onNodeWithText("Save").fetchSemanticsNode().boundsInRoot)
        for ((name, height) in heights()) if (height < 47.5f) problems += "$where: '$name' is only ${height}dp tall"
    }
}
