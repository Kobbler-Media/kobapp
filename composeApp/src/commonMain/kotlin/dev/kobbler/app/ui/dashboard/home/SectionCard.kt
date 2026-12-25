package dev.kobbler.app.ui.dashboard.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.Section
import dev.kobbler.app.theme.accentFor

/** Ends a row by opening the section that has all of it. */
@Composable
internal fun SectionCard(section: Section, onOpen: (Section) -> Unit, modifier: Modifier = Modifier) {
    val (label, icon) = when (section) {
        Section.Movies -> "All movies" to Icons.Outlined.Movie
        Section.Tv -> "All shows" to Icons.Outlined.Tv
        else -> "Calendar" to Icons.Outlined.CalendarMonth
    }
    val height = if (section == Section.Calendar) UpcomingCardHeight else KobappTheme.dimens.posterWidth * 1.5f
    RowEndCard(label, icon, KobappTheme.colors.accentFor(section), height, { onOpen(section) }, modifier)
}
