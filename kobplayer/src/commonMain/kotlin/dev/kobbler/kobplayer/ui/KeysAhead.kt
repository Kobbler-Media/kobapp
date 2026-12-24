package dev.kobbler.kobplayer.ui

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type

private val DirectionKeys = setOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight)

// A menu opened by a held key takes its own focus some frames after it composes.
private const val FramesAfterPress = 4

/**
 * Presses made before the controls have taken focus. A cheap box composes them for half a second,
 * and until then the picture has the remote and would drop an arrow and pause on OK.
 */
internal class KeysAhead {
    private class Press(val key: Key, val shift: Boolean)

    private val held = mutableListOf<Press>()
    var landed = false
        private set

    fun hold(event: KeyEvent): Boolean {
        if (event.key !in DirectionKeys && event.key !in ActivateKeys) return false
        if (event.type == KeyEventType.KeyDown) held += Press(event.key, event.isShiftPressed)
        return true
    }

    fun forget() {
        held.clear()
        landed = false
    }

    suspend fun land(apply: (key: Key, shift: Boolean) -> Unit) {
        while (held.isNotEmpty()) {
            val press = held.removeAt(0)
            apply(press.key, press.shift)
            repeat(if (press.key in ActivateKeys) FramesAfterPress else 1) { withFrameNanos { } }
        }
        landed = true
    }
}
