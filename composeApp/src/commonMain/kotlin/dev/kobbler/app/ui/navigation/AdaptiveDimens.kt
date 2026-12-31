package dev.kobbler.app.ui.navigation

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappDimens

internal val PhoneRailGap = 10.dp
internal val UpNextCardGap = 12.dp
// Just under two Up Next cards fit across, so the next card's edge says "swipe"; past
// this width the card is only more picture.
internal val UpNextCardMaxWidth = 260.dp
private val RailPeek = 26.dp
private val RailPosterTarget = 120.dp

// At least three cards and the edge of a fourth: an exact three-up row reads as a
// complete set and nobody thinks to swipe. A wider screen adds cards rather than
// growing them.
internal fun railPosterWidth(available: Dp): Dp {
    val count = maxOf(3, ((available - RailPeek + PhoneRailGap) / (RailPosterTarget + PhoneRailGap)).toInt())
    return (available - PhoneRailGap * (count - 1) - RailPeek) / count
}

// Home's rails set every card size; the browse grids fit as many of those as the row holds.
internal fun phoneDimens(base: KobappDimens, contentWidth: Dp): KobappDimens {
    if (contentWidth <= 0.dp) return base
    val available = contentWidth - base.pageGutterPhone * 2
    return base.copy(
        posterWidth = railPosterWidth(available),
        wideCardWidth = minOf((available - UpNextCardGap) * 0.62f, UpNextCardMaxWidth),
    )
}

// On a TV a wide card is a poster turned on its side, so the first rail still fits under Up Next.
// On a desktop both are the web page's sizes.
internal fun wideDimens(base: KobappDimens, contentWidth: Dp, tv: Boolean): KobappDimens {
    if (contentWidth <= 0.dp) return base
    if (!tv) return base.copy(
        posterWidth = (contentWidth * 0.085f + 30.dp).coerceIn(132.dp, 220.dp),
        wideCardWidth = (contentWidth * 0.19f).coerceIn(240.dp, 440.dp),
    )
    val poster = ((contentWidth - base.s4 * 2) / 7f - base.s2).coerceIn(100.dp, 220.dp)
    return base.copy(posterWidth = poster, wideCardWidth = poster * 1.5f)
}
