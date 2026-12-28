package dev.kobbler.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager

/** Desktop leaves an unconsumed arrow alone; Android turns it into a focus move. */
@Composable
internal fun AndroidDpad(content: @Composable () -> Unit) {
    val focus = LocalFocusManager.current
    Box(
        Modifier.onKeyEvent { event ->
            val direction = when (event.key) {
                Key.DirectionUp -> FocusDirection.Up
                Key.DirectionDown -> FocusDirection.Down
                Key.DirectionLeft -> FocusDirection.Left
                Key.DirectionRight -> FocusDirection.Right
                else -> return@onKeyEvent false
            }
            event.type == KeyEventType.KeyDown && focus.moveFocus(direction)
        },
    ) { content() }
}
