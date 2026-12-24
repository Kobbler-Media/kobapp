package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val ScrollMillis = 220

/** A place along the guide's time axis. [x] is only read while placing and drawing. */
@Stable
internal class GuideScroll(
    private val scope: CoroutineScope,
    origin: Instant,
    horizon: Instant,
    perHour: Float,
    private val furthest: (horizonX: Float) -> Float,
) {
    var scale by mutableStateOf(GuideScale(origin, perHour))
        private set
    private var horizon by mutableStateOf(horizon)
    var x by mutableFloatStateOf(0f)
        private set
    val scrollable = ScrollableState { delta ->
        val before = x
        x = inBounds(x + delta)
        x - before
    }
    private var animation: Job? = null
    val isAnimating: Boolean get() = animation?.isActive == true

    fun jumpTo(target: Float) {
        x = inBounds(target)
    }

    fun animateTo(target: Float) {
        animation?.cancel()
        animation = scope.launch { scrollable.animateScrollBy(inBounds(target) - x, tween(ScrollMillis)) }
    }

    /** Starts the axis at another time without moving what is on screen. */
    fun rebase(origin: Instant, horizon: Instant) {
        this.horizon = horizon
        if (origin == scale.origin) return
        val next = GuideScale(origin, scale.perHour)
        val at = scale.time(x)
        scale = next
        jumpTo(next.x(at))
    }

    private fun inBounds(target: Float) = target.coerceIn(0f, furthest(scale.x(horizon)).coerceAtLeast(0f))
}
