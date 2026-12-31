package dev.kobbler.app.data

import dev.kobbler.app.ui.detail.tvshow.monthDay
import dev.kobbler.app.ui.player.formatBytes
import kotlinx.datetime.LocalDate

/** When a title came in, how much room it takes and when it was last used, as the lists send them. */
internal class LibraryUse(val added: String?, val bytes: Long?, val lastUsed: String?, val fileDate: String?)

/** What a card says while the list is in this order: the thing it is ordered by. */
internal fun LibraryUse.note(sort: LibrarySort, kind: LibraryKind, today: LocalDate): String? {
    fun day(iso: String?) = parseIsoDate(iso)?.let { if (it.year == today.year) monthDay(it) else "${monthDay(it)}, ${it.year}" }
    val onDisk = when (sort) {
        LibrarySort.Added -> return day(added)?.let { "Added $it" }
        LibrarySort.Largest, LibrarySort.Smallest -> bytes?.let(::formatBytes)
        LibrarySort.UsedLast, LibrarySort.UsedFirst -> bytes?.let { day(lastUsed)?.let { "${kind.used} $it" } ?: "Never ${kind.used.lowercase()}" }
        LibrarySort.NewestFile, LibrarySort.OldestFile -> bytes?.let { day(fileDate).orEmpty() }
        else -> return null
    }
    return onDisk ?: "No files"
}
