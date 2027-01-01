package dev.kobbler.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * A picture over the whole screen, or the poster, softened, where there is none.
 *
 * [spotlight] is read here and nowhere above, so a change of picture recomposes this layer alone.
 */
@Composable
fun SpotlightBackdrop(spotlight: () -> Spotlight?, accent: Color, modifier: Modifier = Modifier) {
    val spot = spotlight()
    val art = spot?.backdropUrl?.takeIf { it.isNotBlank() }?.let { Art(it, softened = false) }
        ?: spot?.posterUrl?.takeIf { it.isNotBlank() }?.let { Art(it, softened = true) }
    Box(modifier) {
        if (art == null) StripedBackdrop(accent = accent, opacity = 0.55f, withRadialOverlay = false, modifier = Modifier.fillMaxSize())
        else ArtCrossfade(art, Modifier.fillMaxSize())
    }
}
