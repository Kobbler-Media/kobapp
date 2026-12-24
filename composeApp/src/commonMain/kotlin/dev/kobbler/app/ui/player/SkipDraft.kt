package dev.kobbler.app.ui.player

import androidx.compose.runtime.Immutable
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import dev.kobbler.app.data.SkipSegment
import dev.kobbler.kobplayer.ui.formatTime
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.mapNotNull

/** A stretch being edited, in seconds of the file. */
@Immutable
internal data class SkipPart(val key: Int, val type: String, val start: Double, val end: Double, /** An ad break's own id; a file's parts have none. */ val id: String? = null) {
    fun edge(edge: PartEdge) = if (edge == PartEdge.Start) start else end
}

internal enum class PartEdge { Start, End }

/** The stretch of the file the film strip shows. */
@Immutable
internal data class StripView(val from: Double, val to: Double) {
    val length get() = to - from
    fun fraction(at: Double): Float = ((at - from) / length).toFloat().coerceIn(0f, 1f)
    fun at(fraction: Float): Double = from + fraction.coerceIn(0f, 1f) * length
}

private const val NewPartSeconds = 60.0
private const val ShortestPart = 1.0

/** A minute from [at], or the last minute of the file when there is less than that left. */
internal fun newPart(key: Int, type: String, at: Double, duration: Double): SkipPart {
    val end = if (duration > 0) minOf(at + NewPartSeconds, duration) else at + NewPartSeconds
    val start = if (end - at < ShortestPart) maxOf(0.0, end - NewPartSeconds) else at
    return SkipPart(key, type, start, end)
}

internal fun clashes(part: SkipPart, all: List<SkipPart>): Boolean =
    all.any { it.key != part.key && it.type == part.type && it.start < part.end && part.start < it.end }

/** "1:02:03", "2:30.5" or "90" to seconds. */
internal fun parseClock(text: String): Double? {
    val parts = text.trim().split(':')
    if (parts.size > 3 || parts.any { !ClockPart.matches(it) }) return null
    val numbers = parts.map { it.toDouble() }
    if (numbers.drop(1).any { it >= 60 }) return null
    return numbers.fold(0.0) { total, n -> total * 60 + n }
}

private val ClockPart = Regex("""\d+(\.\d+)?""")

/** To the tenth of a second where there is one: "4:28.5". */
internal fun exactClock(seconds: Double): String {
    val tenths = (seconds * 10).roundToLong()
    return formatTime(tenths / 10 * 1000) + if (tenths % 10 == 0L) "" else ".${tenths % 10}"
}

/** The part and some of what is around it, so an end can be moved without leaving the strip. */
internal fun viewOf(part: SkipPart, duration: Double): StripView {
    val around = ((part.end - part.start) * 0.45).coerceIn(25.0, 150.0)
    return StripView(maxOf(0.0, part.start - around), if (duration > 0) minOf(duration, part.end + around) else part.end + around)
}

internal fun StripView.keeping(at: Double, duration: Double): StripView {
    if (at >= from + 2 && at <= to - 2) return this
    val half = length / 2
    return StripView(maxOf(0.0, at - half), if (duration > 0) minOf(duration, at + half) else at + half)
}

/** An end stops at the other end, at the next part of the same kind, and at the ends of the file. */
internal fun moveEdge(part: SkipPart, all: List<SkipPart>, edge: PartEdge, to: Double, duration: Double): SkipPart {
    val same = all.filter { it.key != part.key && it.type == part.type }
    val at = (to * 10).roundToLong() / 10.0
    if (edge == PartEdge.Start) {
        val floor = same.filter { it.end <= part.start + 0.01 }.maxOfOrNull { it.end } ?: 0.0
        return part.copy(start = maxOf(0.0, floor, minOf(at, part.end - ShortestPart)))
    }
    val ceiling = same.filter { it.start >= part.end - 0.01 }.minOfOrNull { it.start } ?: Double.MAX_VALUE
    return part.copy(end = minOf(if (duration > 0) duration else Double.MAX_VALUE, ceiling, maxOf(at, part.start + ShortestPart)))
}

/** The part to open on: the one playing, else the nearest. */
internal fun nearestPart(parts: List<SkipPart>, at: Double): Int =
    parts.indices.minByOrNull { i -> parts[i].let { if (at in it.start..it.end) 0.0 else minOf(abs(at - it.start), abs(at - it.end)) } } ?: 0

private fun round(seconds: Double) = (seconds * 100).roundToLong() / 100.0
private fun List<SkipPart>.shape(type: String) = filter { it.type == type }.map { round(it.start) to round(it.end) }.sortedBy { it.first }

/** What is sent for a file: only the kinds that changed, since the server takes a kind it is sent as checked by hand. */
internal fun changedKinds(before: List<SkipPart>, after: List<SkipPart>): Pair<List<String>, List<SkipSegment>>? {
    val types = (before + after).map { it.type }.distinct().filter { before.shape(it) != after.shape(it) }
    if (types.isEmpty()) return null
    return types to after.filter { it.type in types }.sortedBy { it.start }.map { SkipSegment(it.type, round(it.start), round(it.end)) }
}

@Immutable
internal class AdBreakChanges(val add: List<SkipPart>, val update: List<SkipPart>, val remove: List<String>) {
    val any get() = add.isNotEmpty() || update.isNotEmpty() || remove.isNotEmpty()
}

internal fun adBreakChanges(before: List<SkipPart>, after: List<SkipPart>): AdBreakChanges {
    val kept = after.filter { it.id != null }.associateBy { it.id }
    return AdBreakChanges(
        add = after.filter { it.id == null }.map { it.copy(start = round(it.start), end = round(it.end)) },
        update = before.mapNotNull { was -> kept[was.id]?.takeIf { round(it.start) != round(was.start) || round(it.end) != round(was.end) } }.map { it.copy(start = round(it.start), end = round(it.end)) },
        remove = before.mapNotNull { it.id }.filter { it !in kept },
    )
}
