package dev.kobbler.app

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlin.math.sign

/**
 * Nucleus 3.0.1 on Wayland pairs every touchpad scroll step with a one-notch scroll the other
 * way. Mid-list the step wins; at a list's end only the reversed notch can move it, and the
 * list shakes. A notch is the echo when the step just before it, within the same swipe, went
 * the other way by more than a notch: a mouse wheel's notches never follow a touchpad step.
 */
class ScrollEcho {
    private var last = Offset.Zero
    private var lastAtMs = Long.MIN_VALUE

    fun isEcho(delta: Offset, atMs: Long): Boolean {
        val echo = atMs - lastAtMs <= EchoWindowMs && (reverses(delta.x, last.x) || reverses(delta.y, last.y))
        if (!echo) {
            last = delta
            lastAtMs = atMs
        }
        return echo
    }

    private fun reverses(notch: Float, step: Float) = abs(notch) == 1f && abs(step) > 1f && notch.sign == -step.sign

    private companion object {
        // Steps of one swipe arrive up to ~80ms apart once it slows down.
        const val EchoWindowMs = 150L
    }
}

fun Modifier.dropScrollEchoes(): Modifier = pointerInput(Unit) {
    val echo = ScrollEcho()
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type != PointerEventType.Scroll) continue
            val change = event.changes.firstOrNull() ?: continue
            if (echo.isEcho(change.scrollDelta, change.uptimeMillis)) change.consume()
        }
    }
}
