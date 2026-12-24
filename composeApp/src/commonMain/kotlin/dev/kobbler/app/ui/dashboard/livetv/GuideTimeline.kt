package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.runtime.Immutable
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.offsetIn
import kotlinx.datetime.toLocalDateTime

private const val HourMs = 3_600_000f
private val RulerSnap = 7.minutes

/** Where a time falls along the guide, in pixels from [origin]. */
@Immutable
internal data class GuideScale(val origin: Instant, val perHour: Float) {
    fun x(at: Instant): Float = (at - origin).inWholeMilliseconds / HourMs * perHour

    fun time(x: Float): Instant = origin + (x / perHour * HourMs).toLong().milliseconds
}

internal fun ticksBetween(from: Instant, to: Instant, step: Duration, tz: TimeZone = TimeZone.currentSystemDefault()): List<Instant> {
    val stepMs = step.inWholeMilliseconds
    val local = from.toEpochMilliseconds() + from.offsetIn(tz).totalSeconds * 1000L
    val first = from + (stepMs - local.mod(stepMs)).mod(stepMs).milliseconds
    return generateSequence(first) { it + step }.takeWhile { it < to }.toList()
}

/** The indices of the cells touching [from]..[to]. */
internal fun cellsBetween(cells: List<GuideCell>, from: Instant, to: Instant): IntRange {
    val first = cells.firstIndexWhere { it.end > from }
    return first until maxOf(first, cells.firstIndexWhere { it.start >= to })
}

/** The cell covering [at], else the next one after it, else the last. */
internal fun cellIndexAt(cells: List<GuideCell>, at: Instant): Int =
    cells.firstIndexWhere { it.end > at }.coerceAtMost(cells.lastIndex)

private inline fun List<GuideCell>.firstIndexWhere(crossinline reached: (GuideCell) -> Boolean): Int {
    val at = binarySearch { if (reached(it)) 1 else -1 }
    return -at - 1
}

/** Where the remote stands in time. Null follows the clock. */
@Immutable
internal data class GuideCursor(val time: Instant?)

/** A cursor the clock has caught up with is one that follows it. */
internal fun liveCursor(at: Instant?, now: Instant): Instant? = at?.takeIf { it > now }

/** One press left or right along a channel; null when there is nowhere further to go. */
internal fun stepCursor(cells: List<GuideCell>, at: Instant?, now: Instant, forward: Boolean): GuideCursor? {
    val from = cellIndexAt(cells, liveCursor(at, now) ?: now)
    if (from < 0) return null
    val target = cells.getOrNull(if (forward) from + 1 else from - 1)?.takeIf { it.end > now } ?: return null
    return GuideCursor(liveCursor(target.start, now))
}

/** The time under the phone's ruler, or null when that is as good as now. */
internal fun rulerTime(at: Instant, now: Instant): Instant? = at.takeIf { (it - now).absoluteValue > RulerSnap }

internal fun dayPart(at: Instant, now: Instant, tz: TimeZone = TimeZone.currentSystemDefault()): String {
    val local = at.toLocalDateTime(tz)
    if (local.hour < 5 && at - now < 24.hours) return "Overnight"
    val part = when {
        local.hour < 12 -> "morning"
        local.hour < 17 -> "afternoon"
        else -> "night"
    }
    return when (now.toLocalDateTime(tz).date.daysUntil(local.date)) {
        0 -> if (part == "night") "Tonight" else "This $part"
        1 -> "Tomorrow $part"
        else -> "${local.dayOfWeek.name.lowercase().replaceFirstChar(Char::uppercase)} $part"
    }
}
