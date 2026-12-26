package dev.kobbler.kobplayer.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter

/**
 * A slow breath for the title artwork while a stream opens.
 *
 * Only started when it is wanted: an infinite animation keeps the composition busy for
 * as long as it exists, which a still player has no reason to pay and a UI test can
 * never idle past.
 */
@Composable
private fun brandingBreath(active: Boolean): State<Float> {
    if (!active) return remember { mutableFloatStateOf(1f) }
    val transition = rememberInfiniteTransition(label = "branding")
    return transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "brandingBreath",
    )
}

@Composable
internal fun BrandingOverlay(
    visible: Boolean,
    logoUrl: String?,
    title: String,
    status: StartStatus?,
    colors: PlayerColors,
    backdrop: (@Composable () -> Unit)? = null,
) {
    val brandingAlpha = animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 800),
    )
    val shown by remember { derivedStateOf { brandingAlpha.value > 0f } }
    if (!shown) return
    Box(
        modifier = Modifier.fillMaxSize()
            .drawBehind { drawRect(Color.Black.copy(alpha = (if (backdrop == null) 0.6f else 1f) * brandingAlpha.value)) }
            .graphicsLayer { alpha = brandingAlpha.value },
        contentAlignment = Alignment.Center,
    ) {
        backdrop?.invoke()
        TitleBranding(logoUrl, title, status, breathing = visible, color = colors.primary, noteColor = colors.primaryDim)
    }
}

/**
 * The title's logo (its name when there is none) breathing while nothing of it is on
 * screen yet, over what is happening. The logo holds the centre whatever hangs below it,
 * so a status coming and going never moves it.
 */
@Composable
fun TitleBranding(
    logoUrl: String?,
    title: String,
    status: StartStatus? = null,
    modifier: Modifier = Modifier,
    breathing: Boolean = true,
    color: Color = Color.White,
    noteColor: Color = Color.White.copy(alpha = 0.7f),
    below: @Composable ColumnScope.() -> Unit = {},
) {
    // Read in the draw phase only: the breath runs at display rate for the whole time a
    // stream opens, and a read in composition re-ran the overlay each frame.
    val breath = brandingBreath(breathing)
    CentredOver(
        modifier.testTag(TITLE_BRANDING_TAG),
        over = {
            Box(Modifier.graphicsLayer { alpha = breath.value }, contentAlignment = Alignment.Center) {
                // The title held the space while the logo loaded and faded out under it, so it
                // flashed up on every start; it now only stands in for a logo there isn't.
                var load by remember(logoUrl) { mutableStateOf(LogoLoad.Loading) }
                val shows = branding(logoUrl, load)
                if (logoUrl != null && load != LogoLoad.Failed) {
                    AsyncImage(
                        model = logoUrl, contentDescription = title,
                        contentScale = ContentScale.Fit,
                        onState = {
                            load = when (it) {
                                is AsyncImagePainter.State.Success -> LogoLoad.Loaded
                                is AsyncImagePainter.State.Error -> LogoLoad.Failed
                                else -> LogoLoad.Loading
                            }
                        },
                        modifier = Modifier.widthIn(max = 320.dp).heightIn(max = 120.dp),
                    )
                }
                if (shows == Branding.Title) {
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                        ),
                        color = color, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 48.dp),
                    )
                }
            }
        },
        under = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (status != null) {
                    Spacer(Modifier.height(28.dp))
                    StartRing(status, noteColor)
                }
                below()
            }
        },
    )
}

@Composable
private fun StartRing(status: StartStatus, color: Color) {
    val ring = Modifier.size(28.dp)
    val track = color.copy(alpha = 0.18f)
    val fraction = status.fraction
    if (fraction == null) {
        CircularProgressIndicator(color = color, trackColor = track, strokeWidth = 3.dp, modifier = ring)
    } else {
        // libVLC reports the cache in jumps; easing between them reads as filling, not ticking.
        val shown by animateFloatAsState(fraction, tween(durationMillis = 400))
        CircularProgressIndicator(progress = { shown }, color = color, trackColor = track, strokeWidth = 3.dp, modifier = ring)
    }
    status.note?.let {
        Spacer(Modifier.height(12.dp))
        Text(
            it,
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 48.dp),
        )
    }
}

/**
 * [over] at the centre with [under] hanging beneath it: the height [under] takes is
 * mirrored above, so the parent centres [over] alone.
 */
@Composable
private fun CentredOver(modifier: Modifier, over: @Composable () -> Unit, under: @Composable () -> Unit) {
    Layout(contents = listOf(over, under), modifier = modifier) { (overs, unders), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val top = overs.single().measure(loose)
        val bottom = unders.single().measure(loose)
        val width = maxOf(top.width, bottom.width).coerceAtLeast(constraints.minWidth)
        layout(width, top.height + 2 * bottom.height) {
            top.place((width - top.width) / 2, bottom.height)
            bottom.place((width - bottom.width) / 2, bottom.height + top.height)
        }
    }
}

const val TITLE_BRANDING_TAG = "title-branding"

internal enum class LogoLoad { Loading, Loaded, Failed }

internal enum class Branding { Nothing, Logo, Title }

internal fun branding(logoUrl: String?, load: LogoLoad): Branding = when {
    logoUrl == null || load == LogoLoad.Failed -> Branding.Title
    load == LogoLoad.Loaded -> Branding.Logo
    else -> Branding.Nothing
}
