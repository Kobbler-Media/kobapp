package dev.kobbler.app.ui.player

import dev.kobbler.app.ui.dashboard.livetv.GuideCell
import dev.kobbler.app.ui.dashboard.livetv.localHhMm
import dev.kobbler.kobplayer.ui.BarRange
import io.ktor.client.request.get
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Where the playlist stood when it was last read: [edgeMs] on the player's clock is the moment [at]. */
internal data class LiveClock(val edgeMs: Long, val retainedMs: Long, val at: Instant) {
    fun msAt(time: Instant): Long = edgeMs - (at - time).inWholeMilliseconds
    fun timeAt(ms: Long): Instant = at - (edgeMs - ms).milliseconds
    val savedFromMs: Long get() = if (retainedMs > 0) (edgeMs - retainedMs).coerceAtLeast(0) else 0
}

/**
 * The bar under a live picture: the programme [watching] falls in, in clock times. A run of short
 * shows is one bar with a tick at each. With nothing listed it spans what has been saved.
 */
internal fun liveBar(cells: List<GuideCell>, clock: LiveClock, watching: Instant, tunedAt: Instant, rewindable: Boolean): BarRange {
    val cell = cells.firstOrNull { it.isOn(watching) }
    val start = cell?.start ?: minOf(tunedAt, clock.at - 1.minutes)
    val end = cell?.end ?: clock.at
    val endMs = clock.msAt(end)
    return BarRange(
        startMs = clock.msAt(start),
        endMs = endMs,
        startLabel = start.localHhMm(),
        endLabel = if (cell == null) "Now" else end.localHhMm(),
        seekableFromMs = maxOf(clock.msAt(start), clock.savedFromMs),
        liveMs = minOf(clock.edgeMs, endMs),
        ticks = cell?.shows.orEmpty().drop(1).map { clock.msAt(it.start) },
        seekable = rewindable,
    )
}

/** How far behind live, in steps coarse enough that the label is not rewritten every second. */
internal fun behindLabel(seconds: Long): String? = when {
    seconds < AtLiveEdgeSeconds -> null
    seconds < 90 -> "${seconds / 5 * 5} sec"
    seconds < 3600 -> "${(seconds + 30) / 60} min"
    else -> "${seconds / 3600} h ${seconds % 3600 / 60} min"
}
