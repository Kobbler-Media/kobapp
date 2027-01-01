package dev.kobbler.app.ui.dashboard

import dev.kobbler.app.data.Lookup
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.TitleKind
import dev.kobbler.app.data.TitleList

/** What a list is called: what it holds, and the network or studio it comes from. */
internal fun TitleBrowse.heading(): String {
    val maker = filter.network?.let { id -> choices.networks.find { it.id == id }?.name ?: "Network" }
        ?: filter.studio?.let { id -> choices.studios.find { it.id == id }?.name ?: names[Lookup.Studios to id] ?: "Studio" }
    return filter.title(maker)
}

/** The same words as the web's listTitle, which a row kept on Home is named by too. */
internal fun TitleFilter.title(maker: String? = null): String {
    if (list == TitleList.Everything) return list.title
    val held = when (kind) {
        TitleKind.All -> null
        TitleKind.Movies -> "movies"
        TitleKind.Shows -> "shows"
    }
    val narrowedTo = listOfNotNull(maker, genre?.let { listOfNotNull(it, held).joinToString(" ") })
    if (narrowedTo.isEmpty()) return "${list.title} ${held ?: "movies and shows"}"
    return (listOfNotNull(list.besideOthers) + narrowedTo).joinToString(" · ")
}

private val SaidByTitle = setOf("Genre", "Network", "Studio")

/** What else narrows it, of what a row on Home keeps. */
internal fun TitleBrowse.heldTo(): List<String> {
    val kept = filter.copy(owned = null)
    return (commonFields(kept, choices) + moreFields(kept, choices))
        .filter { it.narrowed && it.title !in SaidByTitle }
        .map { it.said(names) }
}
