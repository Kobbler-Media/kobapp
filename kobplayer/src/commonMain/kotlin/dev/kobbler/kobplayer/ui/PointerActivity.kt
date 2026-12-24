package dev.kobbler.kobplayer.ui


import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

// A resting mouse jitters a pixel or two around where it sits; a move has to travel
// this far from the last one that counted before it is activity, or the jitter keeps
// the auto-hide clock from ever running out.
private const val MoveJitterTolerancePx = 4f

/**
 * Tells a hand on the mouse from a mouse left lying: a slow drift adds up and counts, a resting
 * pointer never does, and a steady move counts twice a second rather than at display rate.
 */
internal class PointerActivity(private val every: Duration = 500.milliseconds) {
    private var lastMove: Offset? = null
    private var lastPass: TimeMark? = null

    /** A null [position] is a deliberate hover, over the bar say, and always counts as movement. */
    fun counts(position: Offset?, controlsVisible: Boolean): Boolean {
        if (position != null) {
            val previous = lastMove
            if (previous != null && (position - previous).getDistance() <= MoveJitterTolerancePx) return false
            lastMove = position
        }
        if (!controlsVisible) return true
        val passed = lastPass
        if (passed != null && passed.elapsedNow() < every) return false
        lastPass = TimeSource.Monotonic.markNow()
        return true
    }
}

internal suspend fun PointerInputScope.watchMouse(onMove: (Offset) -> Unit) = awaitPointerEventScope {
    while (true) {
        val event = awaitPointerEvent()
        // Touch is left out: a finger going down produces moves too, which fought the tap
        // detector and flashed the controls up and away again on the first tap.
        if (event.type == PointerEventType.Move) {
            event.changes.firstOrNull { it.type == PointerType.Mouse }?.let { onMove(it.position) }
        }
    }
}
