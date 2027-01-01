package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Art
import dev.kobbler.app.ui.components.ArtCrossfade
import dev.kobbler.app.ui.components.rememberPageTint

private val ArtMinWidth = 900.dp
private const val ArtShare = 0.72f
private val ArtMaxHeight = 620.dp
private val RunOff = 360.dp

/** The dark the words bring with them: the art can be anything, and its tint light. */
private val WordShade = Color(0xFF0C0A08).copy(alpha = 0.62f)
private val WordShadeWidth = 1040.dp

/**
 * A wide page's picture, as the web draws it: its own shape at the right, melting into the title's
 * colour on the left and below, and gone up with the page once it scrolls.
 */
@Composable
internal fun HeroBackdrop(url: String, scroll: PageScroll) {
    val bg = KobappTheme.colors.bg
    val tint = rememberPageTint(url)
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val width = maxWidth.coerceAtMost(maxOf(maxWidth * ArtShare, ArtMinWidth))
        val height = (width * 9f / 16f).coerceAtMost(ArtMaxHeight).coerceAtMost(maxHeight)
        val leftFade = remember { Brush.horizontalGradient(0f to Color.Transparent, 0.35f to Color.Black) }
        val downFade = remember { Brush.verticalGradient(0.65f to Color.Black, 1f to Color.Transparent) }
        Box(
            Modifier
                .fillMaxWidth()
                .runsOffAt(height + RunOff)
                .graphicsLayer { translationY = -scroll.offset.toFloat().coerceAtMost(size.height) }
                .drawBehind {
                    val end = height.toPx()
                    drawRect(tint, size = Size(size.width, end))
                    drawRect(Brush.verticalGradient(listOf(tint, bg), startY = end, endY = size.height), topLeft = Offset(0f, end), size = Size(size.width, size.height - end))
                },
        ) {
            ArtCrossfade(
                Art(url, softened = false),
                Modifier
                    .align(Alignment.TopEnd)
                    .size(width, height)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(leftFade, blendMode = BlendMode.DstIn)
                        drawRect(downFade, blendMode = BlendMode.DstIn)
                    },
            )
            Box(
                Modifier.fillMaxWidth().height(height).drawBehind {
                    drawRect(Brush.horizontalGradient(0f to tint.copy(alpha = 0.92f), 0.65f to tint.copy(alpha = 0f)))
                    drawRect(Brush.horizontalGradient(0f to WordShade, 0.62f to WordShade, 1f to Color.Transparent, endX = minOf(size.width, WordShadeWidth.toPx())))
                    drawRect(Brush.verticalGradient(0.6f to tint.copy(alpha = 0f), 0.86f to tint.copy(alpha = 0.7f), 1f to tint))
                },
            )
        }
    }
}

/** As tall as asked even where the page is shorter, so the run-off is cut and not squeezed. */
private fun Modifier.runsOffAt(height: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = height.roundToPx(), maxHeight = height.roundToPx()))
    layout(placeable.width, constraints.maxHeight) { placeable.place(0, 0) }
}
