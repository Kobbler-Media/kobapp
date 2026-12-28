package dev.kobbler.kobplayer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private const val SkipStepMs = 10_000L
internal const val SkipBurstWindowMs = 800L

/**
 * Stacks from where the burst began: the player reports a seek's new position late, so reading
 * the playhead on every tap landed a fast burst on the same spot.
 */
internal data class SkipBurst(val forward: Boolean, val anchorMs: Long, val taps: Int) {
    val seconds get() = taps * SkipStepMs / 1000
    val targetMs get() = anchorMs + if (forward) taps * SkipStepMs else -taps * SkipStepMs
}

@Composable
internal fun BoxScope.SkipBurstReadout(burst: SkipBurst, colors: PlayerColors) {
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(0.33f)
            .align(if (burst.forward) Alignment.CenterEnd else Alignment.CenterStart)
            .background(
                colors.primary.copy(alpha = 0.08f),
                if (burst.forward) RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50)
                else RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                if (burst.forward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
                contentDescription = null, tint = colors.primary, modifier = Modifier.size(36.dp),
            )
            Text("${burst.seconds}s", style = MaterialTheme.typography.labelMedium, color = colors.primary)
        }
    }
}

@Composable
internal fun BoxScope.SideMeters(config: SideGestureConfig, dragged: DragKind?, hint: Boolean, gutter: androidx.compose.ui.unit.Dp, colors: PlayerColors) {
    val brightness = config.brightness()
    Meter(
        shown = dragged == DragKind.Brightness || hint,
        icon = Icons.Outlined.BrightnessHigh,
        fraction = brightness,
        label = "${(brightness * 100).toInt()}",
        notch = false,
        colors = colors,
        modifier = Modifier.align(Alignment.CenterStart).padding(start = gutter + 72.dp),
    )
    Meter(
        shown = dragged == DragKind.Volume || hint,
        icon = if (config.volume <= 0.001f) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
        fraction = config.volume / config.maxVolume,
        label = "${(config.volume * 100).toInt()}",
        notch = config.maxVolume > 1f,
        colors = colors,
        modifier = Modifier.align(Alignment.CenterEnd).padding(end = gutter + 72.dp),
    )
    AnimatedVisibility(hint, Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp), enter = fadeIn(tween(120)), exit = fadeOut(tween(250))) {
        Text(
            "Drag up or down on either side",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.primary,
            modifier = Modifier.background(colors.scrim, RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun Meter(shown: Boolean, icon: ImageVector, fraction: Float, label: String, notch: Boolean, colors: PlayerColors, modifier: Modifier) {
    AnimatedVisibility(shown, modifier, enter = fadeIn(tween(120)), exit = fadeOut(tween(250))) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .size(width = 54.dp, height = 200.dp)
                .background(colors.scrim.copy(alpha = 0.9f), RoundedCornerShape(27.dp))
                .padding(vertical = 14.dp),
        ) {
            Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
            Box(Modifier.weight(1f).width(6.dp).clip(RoundedCornerShape(3.dp)).background(colors.seekBarInactive), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().fillMaxHeight(fraction.coerceIn(0f, 1f)).background(colors.primary))
                if (notch) Box(Modifier.align(Alignment.Center).fillMaxWidth().height(2.dp).background(colors.scrim))
            }
            Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = colors.primary)
        }
    }
}

/** Where a sideways drag would land, with its picture, and how far that is from here. */
@Composable
internal fun BoxScope.ScrubReadout(
    fromMs: Long,
    toMs: Long,
    durationMs: Long,
    preview: (@Composable (fraction: Float) -> Unit)?,
    colors: PlayerColors,
) {
    val fraction = if (durationMs > 0) toMs.toFloat() / durationMs else 0f
    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        preview?.let { Box(Modifier.padding(bottom = 8.dp).clip(RoundedCornerShape(10.dp))) { it(fraction) } }
        Text(formatTime(toMs), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.primary)
        val moved = toMs - fromMs
        Text(
            (if (moved < 0) "-" else "+") + formatTime(if (moved < 0) -moved else moved),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.primaryDim,
        )
    }
    Box(
        Modifier.align(Alignment.BottomCenter).padding(horizontal = 32.dp).padding(bottom = 32.dp).fillMaxWidth()
            .height(6.dp).clip(RoundedCornerShape(3.dp)).background(colors.seekBarInactive),
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(colors.seekBarActive))
    }
}
