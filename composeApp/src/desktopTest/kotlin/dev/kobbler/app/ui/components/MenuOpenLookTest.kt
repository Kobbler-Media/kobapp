package dev.kobbler.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.Season
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.detail.LocalActionsUnderLead
import dev.kobbler.app.ui.detail.OverflowActions
import dev.kobbler.app.ui.detail.tvshow.SeasonTabs
import kotlin.test.Test
import kotlin.test.assertNotEquals

/** The button that opened a menu stays lit until the menu closes, with no ring to say so on touch. */
@OptIn(ExperimentalTestApi::class)
class MenuOpenLookTest {

    private val season = Season(number = 1, episodes = emptyList(), id = "s1")

    private val buttons: Map<String, Pair<String, @Composable (FormFactor) -> Unit>> = mapOf(
        "round" to ("More" to { _ -> OverflowActions(round = true) { OptionItem("rate", Lucide.Eye, "Rate", onClick = {}) } }),
        "captioned" to ("More" to { _ ->
            CompositionLocalProvider(LocalActionsUnderLead provides true) {
                Box(Modifier.padding(4.dp)) { OverflowActions(round = false) { OptionItem("rate", Lucide.Eye, "Rate", onClick = {}) } }
            }
        }),
        "season" to ("options" to { formFactor ->
            SeasonTabs(listOf(season), 0, formFactor, onSelected = {}, menu = { OptionItem("rate", Lucide.Eye, "Rate", onClick = {}) })
        }),
    )

    private fun DesktopComposeUiTest.look(button: String): Color {
        val node = onAllNodes(hasContentDescription(button, substring = true)).onFirst()
        val at = node.getUnclippedBoundsInRoot()
        // Beside the dots, inside the button.
        return onAllNodes(isRoot()).onFirst().captureToImage().toPixelMap()[((at.left + at.right) / 2).value.toInt(), (at.top + 7.dp).value.toInt()]
    }

    @Test
    fun `it looks pressed while its menu is open and not after`() {
        for (formFactor in listOf(FormFactor.Phone, FormFactor.Desktop)) for ((name, button) in buttons) runUiTest(width = 412, height = 600) {
            val (label, content) = button
            setContent {
                KobappTheme(formFactor = formFactor) { Box(Modifier.fillMaxSize().background(KobappTheme.colors.bg).padding(24.dp)) { content(formFactor) } }
            }
            waitForIdle()
            val shut = look(label)
            onAllNodes(hasContentDescription(label, substring = true)).onFirst().performClick()
            waitForIdle()
            assertNotEquals(shut, look(label), "$formFactor $name")
        }
    }
}
