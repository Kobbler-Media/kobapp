package dev.kobbler.app.ui.dashboard.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.Section
import dev.kobbler.app.theme.accentFor
import dev.kobbler.app.ui.components.Lucide

/** Ends a row by opening the section that has all of it. */
@Composable
internal fun SectionCard(section: Section, onOpen: (Section) -> Unit, modifier: Modifier = Modifier) {
    val (label, icon) = when (section) {
        Section.Movies -> "All movies" to Lucide.Clapperboard
        Section.Tv -> "All shows" to Lucide.Tv
        Section.Watchlist -> "See all" to Lucide.ArrowRight
        else -> "Calendar" to Lucide.Calendar
    }
    val height = when (section) {
        Section.Calendar -> UpcomingCardHeight
        Section.Watchlist -> KobappTheme.dimens.wideCardWidth * 9 / 16
        else -> KobappTheme.dimens.posterWidth * 1.5f
    }
    RowEndCard(label, icon, KobappTheme.colors.accentFor(section), height, { onOpen(section) }, modifier)
}
