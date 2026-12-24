package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.runtime.Immutable
import dev.kobbler.app.data.LiveFollow

/** A title ready to compare the way the server does (kobbler crates/core programme_title): by its words. */
@Immutable
internal class ProgrammeTitle(title: String) {
    val words: String = titleWords(title)

    /** Without spaces, so "Spider-Man" and "Spiderman" are the same show. */
    val key: String = words.replace(" ", "")

    fun containsWords(term: ProgrammeTitle): Boolean = term.words.isNotEmpty() && " $words ".contains(" ${term.words} ")
}

private const val Dropped = "'’`."

private fun titleWords(title: String): String = buildString(title.length) {
    var gap = false
    for (c in title) when {
        c in Dropped -> {}
        c == '&' -> {
            if (isNotEmpty()) append(' ')
            append("and")
            gap = true
        }
        c.isLetterOrDigit() -> {
            if (gap && isNotEmpty()) append(' ')
            gap = false
            append(c.lowercase())
        }
        else -> gap = true
    }
}

@Immutable
internal class FollowMatcher(follows: List<LiveFollow>) {
    private val titles = follows.filter { it.match == LiveFollow.Title }
        .associateBy { ProgrammeTitle(it.term).key }.filterKeys { it.isNotEmpty() }
    private val words = follows.filter { it.match == LiveFollow.Contains }.map { ProgrammeTitle(it.term) to it }

    fun find(title: ProgrammeTitle): LiveFollow? =
        titles[title.key] ?: words.firstOrNull { (term, _) -> title.containsWords(term) }?.second
}
