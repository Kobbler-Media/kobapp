package dev.kobbler.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class OptionsMenuTest {

    private fun menu(formFactor: FormFactor, selected: String? = null, test: DesktopComposeUiTest.(picked: () -> String?) -> Unit) =
        runUiTest(width = 960, height = 540) {
            var picked: String? = null
            setContent {
                KobappTheme(formFactor = formFactor) {
                    var open by remember { mutableStateOf(false) }
                    val anchor = remember { FocusRequester() }
                    Box(Modifier.fillMaxSize()) {
                        KobButton("Open", { open = true }, Modifier.focusRequester(anchor))
                        OptionsMenu(open, "Severance", anchor, onClose = { open = false }) { close ->
                            for (name in listOf("Watchlist", "Mark watched", "Rate")) {
                                OptionItem(name, Lucide.Eye, name, selected = name == selected, onClick = { close(); picked = name })
                            }
                        }
                    }
                }
            }
            onNodeWithText("Open").performClick()
            waitForIdle()
            test { picked }
        }

    private fun DesktopComposeUiTest.focusedInModal() =
        onAllNodes(isFocused() and hasAnyAncestor(hasTestTag(OptionsModalTag))).fetchSemanticsNodes().size == 1

    private fun DesktopComposeUiTest.press(key: Key) {
        onNode(isFocused() and hasAnyAncestor(hasTestTag(OptionsModalTag))).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    @Test
    fun `a tv gets a titled modal in the middle of the screen, and nothing else does`() {
        menu(FormFactor.TV) {
            onNodeWithText("Severance").assertExists()
            val box = onNodeWithTag(OptionsModalTag).getUnclippedBoundsInRoot()
            assertTrue(abs(((box.left + box.right) / 2 - 480.dp).value) < 2f && abs(((box.top + box.bottom) / 2 - 270.dp).value) < 2f, "not centred: $box")
        }
        for (formFactor in listOf(FormFactor.Phone, FormFactor.Desktop)) menu(formFactor) {
            onNodeWithText("Mark watched").assertExists()
            assertEquals(0, onAllNodesWithTag(OptionsModalTag).fetchSemanticsNodes().size, "$formFactor")
        }
    }

    @Test
    fun `the modal keeps the remote until Back, which returns to what opened it`() = menu(FormFactor.TV) {
        onNodeWithText("Watchlist").assertIsFocused()
        for (key in listOf(Key.DirectionUp, Key.DirectionLeft, Key.DirectionRight) + List(5) { Key.DirectionDown }) {
            press(key)
            assertTrue(focusedInModal(), "$key took focus out of the modal")
        }
        onNodeWithText("Rate").assertIsFocused()
        press(Key.Escape)
        assertEquals(0, onAllNodesWithText("Rate").fetchSemanticsNodes().size)
        onNodeWithText("Open").assertIsFocused()
    }

    @Test
    fun `it opens on the option in force, and a pick closes it`() = menu(FormFactor.TV, selected = "Mark watched") { picked ->
        onNodeWithText("Mark watched").assertIsFocused()
        press(Key.Enter)
        assertEquals("Mark watched", picked())
        assertEquals(0, onAllNodesWithTag(OptionsModalTag).fetchSemanticsNodes().size)
        onNodeWithText("Open").assertIsFocused()
    }
}
