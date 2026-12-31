package dev.kobbler.app.ui.detail

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import dev.kobbler.app.data.CastMember
import dev.kobbler.app.data.DiscoverItem

/** Where a title page leads: to the people in it and to the titles beside it. */
@Stable
class TitleLinks(
    private val openPerson: (CastMember) -> Unit,
    private val openTitle: (DiscoverItem) -> Unit,
    private val leftOn: MutableMap<String, ShowTab> = mutableMapOf(),
) {
    fun person(member: CastMember): (() -> Unit)? =
        if (member.personId == null && member.tmdbId == null) null else ({ openPerson(member) })

    fun title(item: DiscoverItem) = openTitle(item)

    internal fun leaving(showId: String, tab: ShowTab) = TitleLinks(
        openPerson = { leftOn[showId] = tab; openPerson(it) },
        openTitle = { leftOn[showId] = tab; openTitle(it) },
        leftOn = leftOn,
    )

    /** The tab a show was left on by a link, once: opened afresh it starts on its episodes. */
    internal fun returnTab(showId: String): ShowTab? = leftOn.remove(showId)
}

val LocalTitleLinks = staticCompositionLocalOf<TitleLinks?> { null }
