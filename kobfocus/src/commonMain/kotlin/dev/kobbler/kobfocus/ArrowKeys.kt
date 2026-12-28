package dev.kobbler.kobfocus

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager

private val ArrowDirections = mapOf(
    Key.DirectionLeft to FocusDirection.Left,
    Key.DirectionRight to FocusDirection.Right,
    Key.DirectionUp to FocusDirection.Up,
    Key.DirectionDown to FocusDirection.Down,
)

/** Arrows nothing below had a use for move focus, which Android does by itself and a desktop window does not. */
@Composable
fun Modifier.arrowsMoveFocus(): Modifier {
    val focus = LocalFocusManager.current
    return onKeyEvent { event ->
        val direction = ArrowDirections[event.key]
        direction != null && event.type == KeyEventType.KeyDown && focus.moveFocus(direction)
    }
}
