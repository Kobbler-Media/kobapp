package dev.kobbler.app.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.components.Art
import dev.kobbler.app.ui.components.Spotlight

internal fun heroTextWidth(formFactor: FormFactor): Dp = if (formFactor == FormFactor.TV) 520.dp else 640.dp

/** The clear stretch of picture above a wide page's title. */
internal fun heroTop(formFactor: FormFactor): Dp = when (formFactor) {
    // Too wide to stack, it only has to clear the back button floating over the corner.
    FormFactor.Phone -> 48.dp
    FormFactor.Desktop -> 120.dp
    FormFactor.TV -> 0.dp
}

/** Where an upright phone's title starts, over the last of the picture: the web's own share of the width. */
internal fun stackedHeroTop(width: Dp): Dp = (width * 0.46f).coerceAtMost(300.dp)

/** Few enough that the words on a cover are only colour. */
private const val GlowPx = 12

/** A title's backdrop, or the glow of its poster where it has none. */
@Composable
internal fun DetailBackdrop(spotlight: Spotlight, scroll: PageScroll, words: HeroWords, stacked: Boolean) {
    val backdrop = spotlight.backdropUrl?.takeIf { it.isNotBlank() }
    val art = backdrop?.let { Art(it, softened = false) } ?: spotlight.posterUrl?.takeIf { it.isNotBlank() }?.let { Art(it, softened = true, px = GlowPx) }
    HeroBackdrop(art, scroll, words, stacked, clearTop = backdrop != null)
}
