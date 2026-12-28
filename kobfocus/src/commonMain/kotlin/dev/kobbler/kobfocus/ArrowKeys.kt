package dev.kobbler.kobfocus

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager

fun FocusManager.moveFocus(arrow: KeyEvent): Boolean {
    val direction = when (arrow.key) {
        Key.DirectionLeft -> FocusDirection.Left
        Key.DirectionRight -> FocusDirection.Right
        Key.DirectionUp -> FocusDirection.Up
        Key.DirectionDown -> FocusDirection.Down
        else -> return false
    }
    return arrow.type == KeyEventType.KeyDown && moveFocus(direction)
}

/** Arrows nothing below had a use for move focus, which Android does by itself and a desktop window does not. */
@Composable
fun Modifier.arrowsMoveFocus(): Modifier {
    val focus = LocalFocusManager.current
    return onKeyEvent { focus.moveFocus(it) }
}
