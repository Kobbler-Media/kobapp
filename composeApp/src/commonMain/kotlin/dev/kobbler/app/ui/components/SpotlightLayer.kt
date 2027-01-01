package dev.kobbler.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.DpSize
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.decode.DataSource
import coil3.request.ImageRequest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import kotlinx.coroutines.launch

private const val FadeMs = 550
private const val PosterAlpha = 0.35f
private const val QuietAlpha = 0.42f
private const val QuietTint = 0.55f
private const val TintStrength = 0.45f
private val FocalPoint = BiasAlignment(0f, -0.4f)

private class Layer(val key: Int, val art: Art, val filled: Boolean)

/**
 * The picture behind a page of rows, laid out as on kobbler's web page: whole in the top right (across
 * the top on a phone), running out into a flat colour taken from it.
 *
 * Every layer is opaque edge to edge, so fading one in over the last leaves nothing of the old one
 * to show through. [spotlight] and [dim] are read here and in the draw, so neither a change of
 * focus nor a scroll recomposes the rows.
 *
 * [quiet] is for a page whose words lie all over the picture, not only beside it.
 */
@Composable
fun SpotlightLayer(spotlight: () -> Spotlight?, dim: () -> Float, modifier: Modifier = Modifier, quiet: Boolean = false) {
    val art = spotlight()?.art()
    var layers by remember { mutableStateOf(listOfNotNull(art?.let { Layer(0, it, filled = false) })) }
    LaunchedEffect(art) {
        val top = layers.lastOrNull()
        if (art == null || top?.art == art) return@LaunchedEffect
        layers = layers + Layer((top?.key ?: 0) + 1, art, filled = dim() > 0f)
    }
    val formFactor = LocalFormFactor.current
    BoxWithConstraints(
        // The scroll dim is this layer's alpha over the page's own background: a full-screen rect
        // on top would be one more full-screen fill a frame, which a TV stick's GPU runs out of first.
        modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
            alpha = 1f - dim()
        },
    ) {
        // The web measures its picture against the whole window, which the menu takes a part of.
        val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
        val page = DpSize(maxOf(maxWidth, window), maxHeight)
        layers.forEach { layer ->
            key(layer.key) {
                val frame = remember(formFactor, page, layer) { spotlightFrame(formFactor, page, layer.filled) }
                LayerArt(layer.art, frame, quiet, alone = layers.size == 1) { layers = layers.dropWhile { it.key < layer.key } }
            }
        }
    }
}

@Composable
private fun LayerArt(art: Art, frame: SpotlightFrame, quiet: Boolean, alone: Boolean, onCovers: () -> Unit) {
    val context = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val fade = remember { Animatable(0f) }
    val page = rememberSpotlightTint(art.url, if (quiet) TintStrength * QuietTint else TintStrength)
    val request = remember(art) {
        ImageRequest.Builder(context).data(art.url).apply { if (art.softened) size(SoftenedArtPx) }.build()
    }
    val show = { cached: Boolean ->
        scope.launch {
            if (alone && cached) fade.snapTo(1f) else fade.animateTo(1f, tween(FadeMs))
            onCovers()
        }
        Unit
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.drawBehind { drawRect(page.value) }) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = FocalPoint,
            alpha = (if (art.softened) PosterAlpha else 1f) * (if (quiet) QuietAlpha else 1f),
            onSuccess = { show(it.result.dataSource == DataSource.MEMORY_CACHE) },
            onError = { show(false) },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(frame.size)
                .drawWithCache {
                    val fades = frame.fades(this, page.value)
                    onDrawWithContent {
                        drawContent()
                        fades.forEach { fade(it) }
                    }
                }
                .testTag(BackdropArtTag),
        )
    }
}

@Composable
private fun rememberSpotlightTint(url: String, strength: Float): State<Color> {
    val average = rememberPalette(url).average
    val bg = KobappTheme.colors.bg
    return animateColorAsState(if (average == Color.Unspecified) bg else mixRgb(bg, average, strength), tween(FadeMs))
}

private fun Spotlight.art(): Art? =
    backdropUrl?.takeIf { it.isNotBlank() }?.let { Art(it, softened = false) }
        ?: posterUrl?.takeIf { it.isNotBlank() }?.let { Art(it, softened = true) }
