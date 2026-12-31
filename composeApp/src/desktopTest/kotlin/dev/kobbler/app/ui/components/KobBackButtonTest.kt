package dev.kobbler.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class KobBackButtonTest {

    private val entryPoints: List<Pair<String, @Composable (FormFactor) -> Unit>> = listOf(
        "pinned" to { ff -> KobBackButtonPinned(onBack = {}, formFactor = ff) },
        "header" to { ff -> KobBackHeader("Title", Color.Red, onBack = {}, formFactor = ff, pageGutter = 18.dp) },
    )

    @Test
    fun `the arrow keeps its size inside a thumb-sized target`() {
        for ((_, content) in entryPoints) runUiTest {
            setContent { KobappTheme(formFactor = FormFactor.Phone) { content(FormFactor.Phone) } }
            onNodeWithContentDescription("Back", useUnmergedTree = true)
                .assertWidthIsEqualTo(22.dp)
                .assertHeightIsEqualTo(22.dp)
            onNodeWithContentDescription("Back")
                .assertWidthIsAtLeast(BackButtonSize)
                .assertHeightIsAtLeast(BackButtonSize)
        }
    }

    @Test
    fun `tv shows no back button`() {
        for ((name, content) in entryPoints) runUiTest {
            setContent { KobappTheme(formFactor = FormFactor.TV) { content(FormFactor.TV) } }
            assertEquals(0, onAllNodesWithContentDescription("Back").fetchSemanticsNodes().size, name)
        }
    }

    @Test
    fun `the header title centres on the back arrow with or without a trailing control`() {
        val variants: List<Pair<String, (@Composable () -> Unit)?>> = listOf(
            "bare" to null,
            "with filter" to { SegmentedFilter(options = listOf("All", "Library"), selectedIndex = 0, onSelected = {}) },
        )
        for ((name, trailing) in variants) runUiTest {
            setContent {
                KobappTheme(formFactor = FormFactor.Phone) {
                    KobBackHeader("Title", Color.Red, onBack = {}, formFactor = FormFactor.Phone, pageGutter = 18.dp, trailing = trailing)
                }
            }
            val back = onNodeWithContentDescription("Back").getBoundsInRoot()
            val title = onNodeWithText("Title").getBoundsInRoot()
            val offset = ((title.top + title.bottom) / 2 - (back.top + back.bottom) / 2).value
            assertTrue(kotlin.math.abs(offset) <= 1f, "$name: title centre is ${offset}dp off the arrow's")
        }
    }

    @Test
    fun `controls under the title start at the page's edge, not at the title`() {
        for (ff in listOf(FormFactor.Phone, FormFactor.Desktop)) runUiTest {
            setContent {
                KobappTheme(formFactor = ff) {
                    Box(Modifier.width(300.dp)) {
                        KobBackHeader(
                            "A title with no room beside it", Color.Red, onBack = {}, formFactor = ff, pageGutter = 18.dp,
                            trailing = { Box(Modifier.testTag("trailing").size(200.dp, 30.dp)) },
                            secondaryRow = { Box(Modifier.testTag("secondary").size(200.dp, 30.dp)) },
                        )
                    }
                }
            }
            for (tag in listOf("trailing", "secondary")) assertEquals(18f, onNodeWithTag(tag).getBoundsInRoot().left.value, 0.6f, "$ff $tag")
        }
    }

    @Test
    fun `a tap just past the arrow goes back even beside another tappable, without the button taking more room`() = runUiTest {
        var back = 0
        var neighbour = 0
        setContent {
            KobappTheme(formFactor = FormFactor.Phone) {
                Row(Modifier.padding(40.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.testTag("slot")) { KobBackButton(onBack = { back++ }) }
                    Box(Modifier.size(BackButtonSize).clickable { neighbour++ })
                }
            }
        }
        onNodeWithTag("slot").assertWidthIsEqualTo(BackButtonSize).assertHeightIsEqualTo(BackButtonSize)
        onNodeWithTag("slot").performTouchInput { click(Offset(width + 5.dp.toPx(), height / 2f)) }
        assertEquals(1 to 0, back to neighbour)
    }
}
