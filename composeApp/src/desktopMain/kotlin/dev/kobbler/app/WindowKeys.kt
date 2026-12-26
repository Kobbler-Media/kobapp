package dev.kobbler.app

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import dev.kobbler.app.ui.navigation.BackInterceptors

/** The window sees a key before anything in it does, so Escape is offered to what is open first. */
internal fun fullscreenKey(event: KeyEvent, isFullscreen: Boolean, backs: BackInterceptors, toggleFullscreen: () -> Unit): Boolean {
    val escape = event.key == Key.Escape && isFullscreen
    if (event.type != KeyEventType.KeyDown || !(escape || event.key == Key.F11)) return false
    if (!escape || !backs.consume()) toggleFullscreen()
    return true
}
