package dev.kobbler.kobplayer.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val FadeAbove = 72.dp

/** Drawn past the controls' own bounds, so it is as tall as they are on any size of screen. */
internal fun Modifier.bottomScrim(color: Color): Modifier = drawWithCache {
    val fade = FadeAbove.toPx()
    val height = size.height + fade
    val shade = Brush.verticalGradient(
        0f to color.copy(alpha = 0f),
        fade * 0.5f / height to color.copy(alpha = 0.25f),
        fade / height to color.copy(alpha = 0.62f),
        (fade + size.height * 0.4f) / height to color.copy(alpha = 0.77f),
        1f to color.copy(alpha = 0.85f),
        startY = -fade,
        endY = size.height,
    )
    onDrawBehind { drawRect(shade, Offset(0f, -fade), Size(size.width, height)) }
}

internal fun Modifier.topScrim(color: Color): Modifier = drawWithCache {
    val height = size.height * 1.6f
    val shade = Brush.verticalGradient(
        0f to color.copy(alpha = 0.65f),
        // Still dark behind the second line of a phone's title, over the whitest picture.
        0.45f to color.copy(alpha = 0.5f),
        0.75f to color.copy(alpha = 0.18f),
        1f to color.copy(alpha = 0f),
        endY = height,
    )
    onDrawBehind { drawRect(shade, size = Size(size.width, height)) }
}
