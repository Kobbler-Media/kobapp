package dev.kobbler.app.ui.detail

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import dev.kobbler.app.UiTimeoutMs

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.rowHas(label: String): Boolean =
    onAllNodes(hasContentDescription(label) or hasText(label)).fetchSemanticsNodes().isNotEmpty()

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.openOverflowIfAny(): Boolean {
    if (onAllNodesWithContentDescription("More").fetchSemanticsNodes().isEmpty()) return false
    onNodeWithContentDescription("More").performClick()
    waitForIdle()
    return true
}

/** Wherever the row put it: on the row itself, or, if it did not fit, in the overflow. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.performAction(label: String) {
    waitUntil(timeoutMillis = UiTimeoutMs) { rowHas(label) || onAllNodesWithContentDescription("More").fetchSemanticsNodes().isNotEmpty() }
    if (!rowHas(label)) openOverflowIfAny()
    waitUntil(timeoutMillis = UiTimeoutMs) { rowHas(label) }
    onAllNodes(hasContentDescription(label) or hasText(label)).onFirst().performClick()
    waitForIdle()
}

/** The lead once its search is over. An episode's picture says "Stream" too, further down and from the first moment. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.awaitLead(label: String): SemanticsNodeInteraction {
    waitUntil("$label leads", UiTimeoutMs) { rowHas(label) && !rowHas("Finding streams…") }
    return onAllNodesWithText(label).onFirst()
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.openManage() {
    waitUntil(timeoutMillis = UiTimeoutMs) { rowHas("Manage") }
    onNodeWithText("Manage").performScrollTo().performClick()
    waitForIdle()
}

/** Each of [labels] is offered exactly once: on the row or in the overflow, never both, never neither. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.assertOfferedOnce(vararg labels: String) {
    val texts = { label: String -> onAllNodesWithText(label).fetchSemanticsNodes().size }
    val onRow = labels.associateWith { onAllNodesWithContentDescription(it).fetchSemanticsNodes().size + texts(it) }
    val textsBefore = labels.associateWith(texts)
    openOverflowIfAny()
    for (label in labels) {
        val inMenu = texts(label) - textsBefore.getValue(label)
        kotlin.test.assertEquals(1, onRow.getValue(label) + inMenu, "$label: ${onRow.getValue(label)} on the row, $inMenu in the menu")
    }
}

/** Picks [option] from the menu at the end of an episode's row. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.pickFromEpisode(number: Int, option: String) {
    waitUntil(timeoutMillis = UiTimeoutMs) { rowHas("Episode $number options") }
    onNodeWithContentDescription("Episode $number options").performSemanticsAction(SemanticsActions.OnClick)
    waitUntil(option, UiTimeoutMs) { rowHas(option) }
    onNodeWithText(option).performClick()
    waitForIdle()
}
