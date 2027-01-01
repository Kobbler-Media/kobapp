package dev.kobbler.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ExpandableTextTest {

    private val short = "Years after the holy war, an emperor who can see every future looks for the one that lets him walk away from it. " +
        "The people who put him there have other plans, and so does the desert."

    private fun SemanticsNodeInteraction.lines(): Int {
        val results = mutableListOf<TextLayoutResult>()
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single().lineCount
    }

    @Test
    fun `only a worthwhile amount of text is hidden behind Show more`() {
        for ((text, hides) in listOf(short to false, short + short.take(60) to false, short.repeat(4) to true)) runUiTest(width = 412, height = 900) {
            setContent { KobappTheme(formFactor = FormFactor.Phone) { Box(Modifier.width(376.dp)) { ExpandableText(text) } } }
            waitForIdle()
            assertEquals(if (hides) 1 else 0, onAllNodesWithText("Show more").fetchSemanticsNodes().size, text)
            if (!hides) return@runUiTest
            assertEquals(4, onNodeWithText(text).lines())
            onNodeWithText("Show more").performClick()
            waitForIdle()
            assertTrue(onNodeWithText(text).lines() > 8)
            onNodeWithText("Show less").assertExists()
        }
    }
}
