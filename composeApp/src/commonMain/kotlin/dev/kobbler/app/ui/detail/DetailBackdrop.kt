package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.Spotlight
import dev.kobbler.app.ui.components.SpotlightBackdrop
import dev.kobbler.app.ui.components.rememberPageTint

// The title and synopsis sit straight on the picture from the first frame, unlike Home
// whose opening stretch is bare backdrop, so some dim is there before any scroll.
private const val DetailDimTop = 0.25f
private const val DetailDimScrolled = 0.6f

// A phone sets every line of text across the full width of the picture, with no empty
// stretch beside a poster for the image to show through, so it needs the heavier dim.
private const val PhoneDimTop = 0.6f
private const val PhoneDimScrolled = 0.75f
private val DetailDimFade = 320.dp

// With no poster in the way the picture is the page's opening, and the text starts below or beside it.
private const val HeroDimTop = 0.08f

internal fun heroTextWidth(formFactor: FormFactor): Dp = if (formFactor == FormFactor.TV) 520.dp else 640.dp

/** The clear stretch of picture above the title. */
internal fun heroTop(formFactor: FormFactor, stacked: Boolean = false): Dp = when (formFactor) {
    // Too wide to stack, it only has to clear the back button floating over the corner.
    FormFactor.Phone -> if (stacked) 180.dp else 48.dp
    FormFactor.Desktop -> 120.dp
    FormFactor.TV -> 0.dp
}

@Composable
fun DetailBackdrop(spotlight: Spotlight, accent: Color, scroll: PageScroll, hero: Boolean = false, stacked: Boolean = false) {
    val backdrop = spotlight.backdropUrl
    if (hero && !stacked && backdrop != null) return HeroBackdrop(backdrop, scroll)
    val fadePx = with(LocalDensity.current) { DetailDimFade.toPx() }
    val phone = LocalFormFactor.current == FormFactor.Phone
    val top = when {
        hero -> HeroDimTop
        phone -> PhoneDimTop
        else -> DetailDimTop
    }
    val scrolledDim = if (phone) PhoneDimScrolled else DetailDimScrolled
    SpotlightBackdrop(
        spotlight = { spotlight },
        accent = accent,
        dim = {
            val scrolled = (scroll.offset / fadePx).coerceIn(0f, 1f)
            top + scrolled * (scrolledDim - top)
        },
        modifier = Modifier.fillMaxSize(),
        // A detail page's text runs most of the way across, not just down the left as
        // Home's does: the shade has to reach under the meta line and the synopsis.
        sideScrimReach = if (hero && !phone) 0.85f else 0.95f,
        textFrom = if (hero && phone) 0.34f else 0.60f,
        base = rememberPageTint(spotlight.backdropUrl ?: spotlight.posterUrl),
        wholeOnTop = hero && stacked,
    )
}
