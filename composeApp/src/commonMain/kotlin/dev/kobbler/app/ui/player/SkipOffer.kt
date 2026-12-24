package dev.kobbler.app.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import dev.kobbler.app.data.LiveAdPostureShade
import dev.kobbler.app.data.SkipSegment
import dev.kobbler.app.ui.dashboard.livetv.minutesLabel
import dev.kobbler.kobplayer.ui.RegionMark
import dev.kobbler.kobplayer.ui.SeekBarRegion
import io.ktor.client.request.get

/** Seeking onto the very end yields an empty playlist, and a detected end lands a little short of it anyway. */
private const val EndSlackMs = 5_000L

internal val SkipSegment.startMs: Long get() = (startSeconds * 1000).toLong()
internal val SkipSegment.endMs: Long get() = (endSeconds * 1000).toLong()
internal val SkipSegment.key: String get() = "$segmentType@$startMs"

/**
 * Where skipping credits lands, or null when they run out the file. Credits with more credits
 * after them have footage between, a mid-credits scene, which is the point of stopping there.
 */
internal fun creditsSkipTarget(active: SkipSegment, segments: List<SkipSegment>, durationMs: Long): Long? {
    val after = segments.filter { it.startSeconds >= active.endSeconds }
    if (after.any { it.segmentType == "credits" }) return active.endMs
    after.firstOrNull { it.segmentType == "post_credits_scene" }?.let { return it.startMs }
    return active.endMs.takeIf { durationMs > 0 && it < durationMs - EndSlackMs }
}

/** What pressing the prompt does. A null [Skip.toMs] finishes the title. */
internal sealed interface Offer {
    val id: String

    data class Skip(override val id: String, val label: String, val toMs: Long?, val length: String? = null) : Offer

    /** The next episode, on a card that counts down. [atEnd] once this one has nothing left to play. */
    data class Next(override val id: String, val atEnd: Boolean) : Offer
}

internal fun skipLabel(segmentType: String) = when (segmentType) {
    "intro" -> "Skip Intro"
    "credits" -> "Skip Credits"
    "recap" -> "Skip Recap"
    "ad_break" -> "Skip Ads"
    else -> "Skip"
}

internal fun offerFor(
    segment: SkipSegment?,
    segments: List<SkipSegment>,
    durationMs: Long,
    film: Boolean,
    hasNext: Boolean,
    adPosture: String,
): Offer? {
    val part = segment ?: return null
    return when (part.segmentType) {
        "credits" -> {
            val target = creditsSkipTarget(part, segments, durationMs)
            when {
                target != null && (film || segments.any { it.segmentType == "post_credits_scene" && it.startMs == target }) ->
                    Offer.Skip(part.key, "Skip to extra scene", target)
                target != null -> Offer.Skip(part.key, skipLabel("credits"), target)
                hasNext -> Offer.Next(part.key, atEnd = false)
                else -> Offer.Skip(part.key, if (film) "Finish film" else skipLabel("credits"), null)
            }
        }
        "ad_break" -> if (adPosture == LiveAdPostureShade) null
        else Offer.Skip(part.key, skipLabel("ad_break"), part.endMs.takeUnless { runsOut(it, durationMs) }, minutesLabel((part.endSeconds - part.startSeconds).toLong()))
        "intro", "recap" -> Offer.Skip(part.key, skipLabel(part.segmentType), part.endMs.takeUnless { runsOut(it, durationMs) })
        // A scene in the credits is what the viewer stayed for.
        else -> null
    }
}

private fun runsOut(endMs: Long, durationMs: Long) = durationMs > 0 && endMs >= durationMs - EndSlackMs

private val SegmentLabels = mapOf(
    "intro" to "Intro",
    "credits" to "Credits",
    "recap" to "Recap",
    "post_credits_scene" to "Extra scene",
    "ad_break" to "Ad break",
)

internal fun segmentName(type: String): String = SegmentLabels[type] ?: type

internal fun isVisibleSkipSegment(seg: SkipSegment): Boolean = seg.source != "chapter" && seg.segmentType in SegmentLabels

/** Skipped parts run under the bar; ads are cut out of it, since that is what is done to them. */
internal fun segmentRegions(segments: List<SkipSegment>, durationMs: Long, tint: Color): List<SeekBarRegion> {
    if (durationMs <= 0) return emptyList()
    return segments.filter { isVisibleSkipSegment(it) && it.segmentType != "post_credits_scene" }.map {
        SeekBarRegion(
            startFraction = (it.startMs.toFloat() / durationMs).coerceIn(0f, 1f),
            endFraction = (it.endMs.toFloat() / durationMs).coerceIn(0f, 1f),
            color = tint.copy(alpha = 0.75f),
            mark = if (it.segmentType == "ad_break") RegionMark.Gap else RegionMark.Underline,
        )
    }.filter { it.endFraction > it.startFraction }
}
