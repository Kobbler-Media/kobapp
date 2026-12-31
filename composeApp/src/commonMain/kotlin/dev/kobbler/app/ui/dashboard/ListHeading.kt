package dev.kobbler.app.ui.dashboard

import dev.kobbler.app.data.Lookup
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.TitleKind
import dev.kobbler.app.data.TitleList

/** What a list is called: the genre, network or studio it holds, or else the list itself. */
internal fun TitleBrowse.heading(): String {
    val maker = filter.network?.let { id -> choices.networks.find { it.id == id }?.name ?: "Network" }
        ?: filter.studio?.let { id -> choices.studios.find { it.id == id }?.name ?: names[Lookup.Studios to id] ?: "Studio" }
    val about = listOfNotNull(maker, filter.genreHeading())
    return when {
        about.isEmpty() -> filter.list.title
        filter.list == TitleList.Popular -> about.joinToString(" · ")
        else -> (listOf(filter.list.title) + about).joinToString(" · ")
    }
}

private fun TitleFilter.genreHeading(): String? = genre?.let {
    when (kind) {
        TitleKind.All -> it
        TitleKind.Movies -> "$it films"
        TitleKind.Shows -> "$it shows"
    }
}
