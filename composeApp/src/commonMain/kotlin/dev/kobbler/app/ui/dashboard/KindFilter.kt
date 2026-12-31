package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.Composable
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.TitleKind
import dev.kobbler.app.data.shows
import dev.kobbler.app.ui.components.SegmentedFilter

/** Films, shows or both; null where only one of them is on. */
internal fun kindFilter(browse: TitleBrowse, menu: List<MenuEntry>): (@Composable () -> Unit)? {
    if (!menu.shows("movies") || !menu.shows("tv")) return null
    return {
        SegmentedFilter(
            options = TitleKind.entries.map { it.label },
            selectedIndex = browse.filter.kind.ordinal,
            onSelected = { browse.narrow(browse.filter.copy(kind = TitleKind.entries[it])) },
        )
    }
}
