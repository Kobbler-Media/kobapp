package dev.kobbler.kobplayer.ui

import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.flow.StateFlow

/**
 * The bar and the figures at either end of it. Only this reads the position, so the clock's tick
 * redraws the bar and never the chrome around it.
 */
@Composable
internal fun PlayerBar(
    position: StateFlow<Long>,
    durationMs: Long,
    range: BarRange?,
    seekingTo: () -> Float?,
    onSeek: (Long) -> Unit,
    onSeeking: (Float) -> Unit,
    onHover: (Float?) -> Unit,
    chapterMarkers: List<Float>,
    regions: List<SeekBarRegion>,
    lit: ClosedFloatingPointRange<Float>?,
    chrome: PlayerChrome,
    colors: PlayerColors,
    focusDecoration: Modifier,
    onPastEnd: (() -> Unit)?,
    onActivate: (() -> Unit)?,
) {
    val shownMs by position.collectAsState()
    val style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium, fontSize = if (chrome == PlayerChrome.Tv) 13.sp else 13.5.sp, fontFeatureSettings = "tnum")
    val figures: @Composable (String) -> Unit = { Text(it, style = style, color = colors.primaryDim, maxLines = 1) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (chrome == PlayerChrome.Touch) 10.dp else 14.dp), modifier = Modifier.fillMaxWidth()) {
        if (range == null) {
            val at = seekingTo()?.let { (it * durationMs).toLong() } ?: shownMs
            figures(formatTime(at))
            MediaSeekBar(
                progress = { seekingTo() ?: if (durationMs > 0) shownMs.toFloat() / durationMs else 0f },
                onSeek = { onSeek((it * durationMs).toLong()) },
                onSeeking = onSeeking,
                onHover = onHover,
                chapterMarkers = chapterMarkers,
                regions = regions,
                lit = lit,
                activeColor = colors.seekBarActive,
                inactiveColor = colors.seekBarInactive,
                handleColor = colors.primary,
                restingHandle = true,
                idleTrackHeight = 6.dp,
                activeTrackHeight = 8.dp,
                touchHeight = if (chrome == PlayerChrome.Touch) 48.dp else 28.dp,
                modifier = Modifier.weight(1f),
                focusDecoration = focusDecoration,
                dpadStepFraction = if (chrome != PlayerChrome.Touch && durationMs > 0) StepMs / durationMs else 0f,
                onPastEnd = onPastEnd,
                onActivate = onActivate,
            )
            figures(formatTime(durationMs - at) + " left")
        } else {
            figures(range.startLabel)
            if (range.seekable) {
                val from = range.fraction(range.seekableFromMs)
                val live = range.fraction(range.liveMs)
                MediaSeekBar(
                    progress = { seekingTo() ?: range.fraction(shownMs) },
                    onSeek = { onSeek(range.atFraction(it)) },
                    onSeeking = onSeeking,
                    onHover = onHover,
                    chapterMarkers = range.ticks.map(range::fraction),
                    regions = regions,
                    limits = from..live.coerceAtLeast(from),
                    bufferedProgress = live,
                    liveEdge = live,
                    activeColor = colors.seekBarActive,
                    inactiveColor = colors.seekBarInactive,
                    handleColor = colors.primary,
                    restingHandle = true,
                    idleTrackHeight = 6.dp,
                    activeTrackHeight = 8.dp,
                    touchHeight = if (chrome == PlayerChrome.Touch) 48.dp else 28.dp,
                    modifier = Modifier.weight(1f),
                    focusDecoration = focusDecoration,
                    dpadStepFraction = if (chrome != PlayerChrome.Touch) StepMs / range.spanMs else 0f,
                    onPastEnd = onPastEnd,
                    onActivate = onActivate,
                )
            } else {
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(colors.seekBarInactive)) {
                    Box(Modifier.fillMaxWidth(range.fraction(range.liveMs)).height(4.dp).background(colors.seekBarActive))
                }
            }
            figures(range.endLabel)
        }
    }
}

private const val StepMs = 10_000f
