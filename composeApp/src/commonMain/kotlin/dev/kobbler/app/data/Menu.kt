package dev.kobbler.app.data

import kotlinx.serialization.Serializable

/** One entry of a person's menu, in their order. The server leaves out what it does not offer them. */
@Serializable
data class MenuEntry(val id: String, val hidden: Boolean = false)

@Serializable
internal data class MenuResponse(val menu: List<MenuEntry> = emptyList())

private val DefaultOrder = listOf(
    "discover", "movies", "tv", "sports", "livetv", "iptv", "audiobooks", "books",
    "watchlist", "offline", "downloads", "calendar", "activity",
)

private val KidsBlocked = setOf("discover", "sports", "livetv", "iptv")

/** For a server that has not sent a menu yet, or is too old to have them. */
fun defaultMenu(isKids: Boolean): List<MenuEntry> =
    DefaultOrder.filterNot { isKids && it in KidsBlocked }.map { MenuEntry(it) }

val List<MenuEntry>.inDefaultOrder: Boolean
    get() = map { it.id }.let { ids -> ids == DefaultOrder.filter { it in ids } }

fun List<MenuEntry>.shows(vararg ids: String): Boolean = any { !it.hidden && it.id in ids }

fun List<MenuEntry>.offers(id: String): Boolean = any { it.id == id }

/**
 * Puts [ids] in the places those entries hold now and leaves the rest where they are, so moving
 * what this app shows never disturbs an entry only the web has.
 */
fun List<MenuEntry>.reordered(ids: List<String>): List<MenuEntry> {
    val moved = ids.mapNotNull { id -> firstOrNull { it.id == id } }.iterator()
    return map { if (it.id in ids) moved.next() else it }
}

fun List<MenuEntry>.withHidden(id: String, hidden: Boolean): List<MenuEntry> =
    map { if (it.id == id) it.copy(hidden = hidden) else it }
