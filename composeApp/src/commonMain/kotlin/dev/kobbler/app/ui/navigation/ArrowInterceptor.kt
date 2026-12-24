package dev.kobbler.app.ui.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.input.key.Key

/**
 * Lets the focused element answer an arrow before the root turns it into a focus move. The
 * root sees every key first, so a control that steps through its own parts (a guide row,
 * one focus stop holding hours of programmes) would never hear left or right.
 */
@Stable
class ArrowInterceptors {
    private var handler: ((Key) -> Boolean)? = null

    fun claim(onArrow: (Key) -> Boolean) {
        handler = onArrow
    }

    fun release(onArrow: (Key) -> Boolean) {
        if (handler === onArrow) handler = null
    }

    fun consume(key: Key): Boolean = handler?.invoke(key) == true
}

val LocalArrowInterceptors = staticCompositionLocalOf { ArrowInterceptors() }
