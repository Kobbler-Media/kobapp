package dev.kobbler.kobplayer.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Brightness and volume drags on the picture. The owner applies the new values and keeps them.
 * [brightness] is asked at each use: the system moves it under adaptive brightness.
 * [showHint] flashes both meters so a viewer discovers that the drags exist.
 */
data class SideGestureConfig(
    val brightness: () -> Float,
    val onBrightnessChange: (Float) -> Unit,
    val volume: Float,
    val maxVolume: Float,
    val onVolumeChange: (Float) -> Unit,
    val showHint: Boolean = false,
    /** A swipe across a live channel; null leaves sideways to the seek. */
    val onSwipeChannel: ((next: Boolean) -> Unit)? = null,
)

internal enum class DragKind { Brightness, Volume, Sideways }

private val DragDecidedAfter = 12.dp
internal val DeadEdge = 24.dp

internal fun dragKind(startX: Float, moved: Offset, width: Float): DragKind? = when {
    abs(moved.x) > abs(moved.y) -> DragKind.Sideways
    startX < width / 3 -> DragKind.Brightness
    startX > width * 2 / 3 -> DragKind.Volume
    else -> null
}

/** The outer rim belongs to the system: its back, home and shade swipes start there. */
internal fun startsInside(start: Offset, width: Float, height: Float, edge: Float): Boolean =
    start.x in edge..(width - edge) && start.y in edge..(height - edge)

/**
 * Tap detectors take a release anywhere inside them for a tap, however far the finger went, unless
 * its movement was consumed. Goes after the detector in a modifier chain, which is where it is asked first.
 */
internal fun Modifier.swipesAreNoTaps(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        if (down.type != PointerType.Touch) return@awaitEachGesture
        do {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) change.consume()
        } while (change.pressed)
    }
}

internal suspend fun PointerInputScope.detectPlayerDrags(
    onStart: (DragKind) -> Boolean,
    onDrag: (DragKind, total: Offset, step: Offset) -> Unit,
    onEnd: (DragKind, total: Offset) -> Unit,
    onCancel: () -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown()
    if (!startsInside(down.position, size.width.toFloat(), size.height.toFloat(), DeadEdge.toPx())) return@awaitEachGesture
    var kind: DragKind? = null
    var total = Offset.Zero
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
        if (change.changedToUpIgnoreConsumed()) {
            kind?.let { change.consume(); onEnd(it, total) }
            return@awaitEachGesture
        }
        if (change.isConsumed) break
        val step = change.position - change.previousPosition
        total = change.position - down.position
        val decided = kind
        if (decided != null) {
            change.consume()
            onDrag(decided, total, step)
        } else if (total.getDistance() > DragDecidedAfter.toPx()) {
            val picked = dragKind(down.position.x, total, size.width.toFloat())?.takeIf(onStart) ?: return@awaitEachGesture
            kind = picked
            change.consume()
            onDrag(picked, total, total)
        }
    }
    if (kind != null) onCancel()
}

/**
 * Holds a volume drag at 100% until it is pushed a little further: past it the sound is boosted,
 * and a drag meant to reach full volume should not overshoot into that.
 */
internal class VolumeDetent {
    private var excess: Float? = null

    fun release() {
        excess = null
    }

    fun drag(volume: Float, delta: Float, max: Float): Float {
        val held = excess
        if (held != null) {
            val pushed = held + delta
            val resistance = Resistance * max
            return when {
                pushed > resistance -> (1f + pushed - resistance).also { excess = null }
                pushed < -resistance -> (1f + pushed + resistance).also { excess = null }
                else -> 1f.also { excess = pushed }
            }.coerceIn(0f, max)
        }
        val target = volume + delta
        val crosses = (volume < 1f && target >= 1f) || (volume > 1f && target <= 1f)
        if (crosses && max > 1f) {
            excess = target - 1f
            return 1f
        }
        return target.coerceIn(0f, max)
    }

    private companion object {
        const val Resistance = 0.04f
    }
}

// The width of the screen is this much of the title: enough to cross a scene, not a film.
private const val ScrubSpanMs = 5 * 60_000L

internal fun scrubTarget(fromMs: Long, movedFraction: Float, durationMs: Long): Long =
    (fromMs + movedFraction * minOf(ScrubSpanMs, durationMs)).toLong().coerceIn(0, durationMs)
