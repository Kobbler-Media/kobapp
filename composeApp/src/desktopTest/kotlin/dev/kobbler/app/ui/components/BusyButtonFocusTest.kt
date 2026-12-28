package dev.kobbler.app.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import dev.kobbler.app.runUiTest
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.player.playerColors
import dev.kobbler.kobplayer.ui.PillButton
import dev.kobbler.kobplayer.ui.PlayerChrome
import dev.kobbler.kobplayer.ui.rowSize
import kotlin.test.Test
import kotlin.test.assertEquals

/** A press that starts some work turns its button off, and the remote is still on that button. */
@OptIn(ExperimentalTestApi::class)
class BusyButtonFocusTest {

    private fun keepsFocus(button: @Composable (enabled: Boolean, modifier: Modifier, onClick: () -> Unit) -> Unit) = runUiTest {
        var busy by mutableStateOf(false)
        var presses = 0
        val focus = FocusRequester()
        setContent { KobappTheme(formFactor = FormFactor.TV) { Row { button(!busy, Modifier.focusRequester(focus)) { presses++; busy = true } } } }
        waitForIdle()
        runOnIdle { focus.requestFocus() }
        repeat(2) {
            onRoot().performKeyInput { pressKey(Key.Enter) }
            waitForIdle()
        }
        onNodeWithText("Save").assertIsFocused().assertIsNotEnabled()
        assertEquals(1, presses)
        busy = false
        waitForIdle()
        onRoot().performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(2, presses)
    }

    @Test
    fun `a page button`() = keepsFocus { enabled, modifier, onClick -> KobButton("Save", onClick, modifier, enabled = enabled) }

    @Test
    fun `a player button`() = keepsFocus { enabled, modifier, onClick ->
        PillButton("Save", onClick, playerColors(), rowSize(PlayerChrome.Tv), modifier, enabled = enabled, described = false)
    }
}
