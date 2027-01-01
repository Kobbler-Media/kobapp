package dev.kobbler.app.ui.detail

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import dev.kobbler.app.ui.detail.tvshow.press

private data class Stop(val label: String, val bounds: Rect) {
    fun besides(other: Stop) = bounds.top < other.bounds.bottom && bounds.bottom > other.bounds.top
}

private fun SemanticsNode.stop() = Stop(
    (config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }).joinToString(" "),
    boundsInRoot,
)

/** [missed] were on screen and no press came to them; [jumps] are presses along a row that landed on another. */
internal class RemoteWalk(val reached: Set<String>, val missed: Set<String>, val jumps: Set<String>, val endedAt: String?)

/**
 * Down the page with a remote, each row from end to end, then back up the same way. [from] is where the page
 * starts, clear of the sidebar.
 */
@OptIn(ExperimentalTestApi::class)
internal fun DesktopComposeUiTest.walkWithRemote(from: Float = 0f, send: (Key) -> Unit = { press(it) }): RemoteWalk {
    val reached = linkedSetOf<String>()
    val seen = linkedSetOf<String>()
    val jumps = linkedSetOf<String>()

    fun here(): Stop? = onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true)).fetchSemanticsNodes().lastOrNull()
        ?.stop()?.also { if (it.bounds.left >= from) reached += it.label }

    // What covers the page to keep presses off it is no control.
    fun controls(): List<Stop> {
        val screen = onAllNodes(isRoot()).onLast().fetchSemanticsNode().boundsInRoot
        return onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Focused) and hasClickAction()).fetchSemanticsNodes().map { it.stop() }
            .filter { it.label.isNotBlank() && it.bounds.left >= from && it.bounds.width > 1f && it.bounds.height in 1f..screen.height * 0.8f }
    }

    fun along(key: Key): Int {
        var steps = 0
        var at = here() ?: return 0
        while (steps < 24) {
            // Left of the first is the sidebar, which is its own business.
            if (key == Key.DirectionLeft && controls().none { it.besides(at) && it.bounds.right <= at.bounds.left }) break
            send(key)
            val next = here() ?: break
            if (next == at) break
            // The page may have scrolled to show it, and taken the one before along.
            val before = controls().singleOrNull { it.label == at.label } ?: at
            if (!next.besides(before)) {
                jumps += "${at.label} > ${next.label}"
                break
            }
            at = next
            steps++
        }
        return steps
    }

    fun row() {
        val lefts = along(Key.DirectionLeft)
        repeat(lefts) { send(Key.DirectionRight) }
        val rights = along(Key.DirectionRight)
        repeat(rights) { send(Key.DirectionLeft) }
    }

    for (direction in listOf(Key.DirectionDown, Key.DirectionUp)) {
        var still = 0
        for (step in 0 until 40) {
            val at = here()
            seen += controls().map { it.label }
            row()
            send(direction)
            // The page itself takes a press when focus has nowhere to go and there is more of it to show.
            still = if (here() == at) still + 1 else 0
            if (still == 3) break
        }
    }
    return RemoteWalk(reached, seen - reached, jumps, here()?.label)
}
