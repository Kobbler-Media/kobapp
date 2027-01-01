package dev.kobbler.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobpalette.ColorPalette

internal const val ArtToneStrength = 0.45f

internal fun artTone(palette: ColorPalette, bg: Color, accent: Color): Color {
    val swatch = palette.darkAccent.takeIf { it != Color.Unspecified } ?: accent
    return lerp(bg, swatch, ArtToneStrength)
}

/** The web's colours for a title page (`tint.ts`, `DetailHero.svelte`), mixed as CSS mixes them: [tint] behind the picture, [foot] what it runs out into. */
@Immutable
data class HeroTint(val tint: Color, val foot: Color)

private val HeroBase = Color(0xFF24211B)
private const val HeroTintStrength = 0.45f
private const val HeroFootStrength = 0.4f

internal fun heroTint(average: Color, bg: Color): HeroTint {
    val tint = if (average == Color.Unspecified) bg else mixRgb(HeroBase, average, HeroTintStrength)
    return HeroTint(tint, mixRgb(bg, tint, HeroFootStrength))
}

@Composable
fun rememberHeroTint(artUrl: String?): HeroTint {
    val bg = KobappTheme.colors.bg
    val colors = heroTint(rememberPalette(artUrl).average, bg)
    val spec = tween<Color>(600)
    return HeroTint(animateColorAsState(colors.tint, spec).value, animateColorAsState(colors.foot, spec).value)
}

/** A flat stand-in for art that is loading or missing, matched to [artUrl]'s colours. */
@Composable
fun rememberArtTone(artUrl: String?, accent: Color): Color {
    val palette = rememberPalette(artUrl)
    val bg = KobappTheme.colors.bg
    return remember(palette, bg, accent) { artTone(palette, bg, accent) }
}
