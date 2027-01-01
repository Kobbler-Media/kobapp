package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.Art
import dev.kobbler.app.ui.components.ArtCrossfade
import dev.kobbler.app.ui.components.HeroTint
import dev.kobbler.app.ui.components.fade
import dev.kobbler.app.ui.components.rememberHeroTint

/** Where a page's opening words lie, its buttons included: the picture ends with them, as on the web. */
@Stable
internal class HeroWords(val top: Dp) {
    var height by mutableStateOf(0.dp)
}

@Composable
internal fun Modifier.heroWords(words: HeroWords): Modifier {
    val density = LocalDensity.current
    return onSizeChanged { words.height = with(density) { it.height.toDp() } }
}

// Every number below is `DetailHero.svelte`'s.
private val RunOff = 360.dp
private val WordsFoot = 28.dp
private val PhoneWordsFoot = 20.dp
private val WordShade = Color(0xFF0C0A08)
private const val WordShadeAlpha = 0.62f
/** Solid to just short of the words' right edge, and gone by this many times their reach. */
private const val WordShadeReach = 1.44f
private val PhoneTopShade = WordShade.copy(alpha = 0.45f)
private val Focal = BiasAlignment(0f, -0.5f)

/**
 * A title page's picture and the colour it runs out into, drawn as the web draws them and gone up with
 * the page once it scrolls. [clearTop] is false where the words start at the top of the picture.
 */
@Composable
internal fun HeroBackdrop(art: Art?, scroll: PageScroll, words: HeroWords, stacked: Boolean, clearTop: Boolean = true) {
    val bg = KobappTheme.colors.bg
    val tint = rememberHeroTint(art?.url)
    // A television's page is two thirds of the desktop's, at twice the density.
    val formFactor = LocalFormFactor.current
    val scale = if (formFactor == FormFactor.TV) 2f / 3f else 1f
    val shadeWidth = (gutterFor(formFactor) + heroTextWidth(formFactor)) * WordShadeReach
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val artHeight: Dp
        val artWidth: Dp
        val foot: Dp
        if (stacked) {
            artWidth = maxWidth
            artHeight = (maxWidth * 0.64f).coerceAtMost(420.dp)
            foot = maxOf(artHeight, words.top + words.height + PhoneWordsFoot)
        } else {
            artWidth = maxWidth.coerceAtMost(maxOf(maxWidth * 0.72f, 900.dp * scale))
            foot = maxOf((maxWidth * 0.34f).coerceIn(420.dp * scale, 600.dp * scale), words.top + words.height + WordsFoot)
            artHeight = foot
        }
        Box(
            Modifier
                .fillMaxWidth()
                .runsOffAt(foot + RunOff)
                .graphicsLayer { translationY = -scroll.offset.toFloat().coerceAtMost(size.height) }
                .drawBehind {
                    val end = foot.toPx()
                    drawRect(if (stacked) tint.foot else tint.tint, size = Size(size.width, end))
                    fade(Brush.verticalGradient(listOf(tint.foot, bg), startY = end, endY = size.height), Rect(0f, end, size.width, size.height))
                },
        ) {
            if (art != null) ArtCrossfade(
                art,
                Modifier
                    .align(Alignment.TopEnd)
                    .size(artWidth, artHeight)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        if (!stacked) drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.35f to Color.Black), blendMode = BlendMode.DstIn)
                        drawRect(Brush.verticalGradient((if (stacked) 0.58f else 0.65f) to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                    },
                alignment = Focal,
            )
            Box(
                Modifier.fillMaxWidth().height(foot).drawBehind {
                    if (stacked) phoneScrim(tint, clearTop) else wideScrim(tint, words, shadeWidth)
                },
            )
        }
    }
}

private fun DrawScope.phoneScrim(tint: HeroTint, clearTop: Boolean) {
    val clear = tint.foot.copy(alpha = 0f)
    fade(Brush.verticalGradient(listOf(PhoneTopShade, PhoneTopShade.copy(alpha = 0f)), endY = 80.dp.toPx()))
    val from = if (clearTop) minOf(size.width * 0.30f, 200.dp.toPx()) else 0f
    val half = if (clearTop) minOf(size.width * 0.52f, 340.dp.toPx()) else 1f
    val end = minOf(size.width * 0.64f, 420.dp.toPx())
    fade(Brush.verticalGradient(from / end to clear, half / end to tint.foot.copy(alpha = if (clearTop) 0.55f else 0.72f), 1f to tint.foot, endY = end))
}

private fun DrawScope.wideScrim(tint: HeroTint, words: HeroWords, shadeWidth: Dp) {
    fade(Brush.horizontalGradient(0f to tint.tint.copy(alpha = 0.92f), 0.65f to tint.tint.copy(alpha = 0f)))
    fade(Brush.verticalGradient(0.6f to tint.foot.copy(alpha = 0f), 0.86f to tint.foot.copy(alpha = 0.7f), 1f to tint.foot))
    // The tint can be light and the art anything, so the words bring their own dark.
    val top = (words.top - 150.dp).toPx()
    val tall = size.height - top
    val reach = Brush.horizontalGradient(0.62f to WordShade.copy(alpha = WordShadeAlpha), 1f to WordShade.copy(alpha = 0f), endX = minOf(size.width, shadeWidth.toPx()))
    fade(
        Brush.composite(
            dstBrush = reach,
            srcBrush = Brush.verticalGradient(0f to Color.Transparent, minOf(190.dp.toPx() / tall, 0.5f) to Color.Black, 0.62f to Color.Black, 1f to Color.Transparent, startY = top, endY = size.height),
            blendMode = BlendMode.DstIn,
        ),
    )
}

/** As tall as asked even where the page is shorter, so the run-off is cut and not squeezed. */
private fun Modifier.runsOffAt(height: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = height.roundToPx(), maxHeight = height.roundToPx()))
    layout(placeable.width, constraints.maxHeight) { placeable.place(0, 0) }
}
