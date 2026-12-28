package dev.kobbler.kobfocus

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ArrowsMoveFocusTest {
    @Test
    fun arrowsWalkTheControlsUnlessOneKeepsThemForItself() = runComposeUiTest {
        lateinit var scope: FocusScope
        val first = FocusRequester()
        setContent {
            FocusScopeHost(id = "page", store = FocusScopeStore(), restoreEnabled = false) {
                scope = LocalFocusScope.current
                Column(Modifier.arrowsMoveFocus()) {
                    Row {
                        Box(Modifier.size(20.dp).focusKey("first", first).focusable())
                        Box(Modifier.size(20.dp).focusKey("second").focusable())
                    }
                    Box(Modifier.size(20.dp).focusKey("slider").onKeyEvent { it.key == Key.DirectionUp }.focusable())
                }
            }
        }
        waitForIdle()
        runOnIdle { first.requestFocus() }
        val walked = listOf(Key.DirectionRight, Key.DirectionLeft, Key.DirectionDown, Key.DirectionUp).map { key ->
            onRoot().performKeyInput { pressKey(key) }
            waitForIdle()
            scope.focused
        }
        assertEquals<List<String?>>(listOf("second", "first", "slider", "slider"), walked)
    }
}
