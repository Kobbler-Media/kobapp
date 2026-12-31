package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Lookup
import dev.kobbler.app.data.NamedChoice
import dev.kobbler.app.data.TitleChoices
import dev.kobbler.app.data.TitleFilter
import kotlinx.coroutines.CancellationException

internal val DiscoverItem.listKey: String get() = "$mediaType.$provider.$providerId"

/** One visit to a list behind "See all". The navigation state holds it, so a title opened from the list comes back to it. */
@Stable
class DiscoverListBrowse(start: TitleFilter = TitleFilter()) {
    var filter by mutableStateOf(start)
        private set
    internal val items = mutableStateListOf<DiscoverItem>()
    internal var choices by mutableStateOf(TitleChoices())
        private set
    internal var loading by mutableStateOf(true)
        private set
    internal var failed by mutableStateOf(false)
        private set
    internal var next by mutableStateOf<String?>(null)
        private set
    internal var names by mutableStateOf(emptyMap<Pair<Lookup, Int>, String>())
        private set
    internal val grid = LazyGridState()
    private var loaded: TitleFilter? = null

    internal fun narrow(to: TitleFilter) {
        if (to == filter) return
        filter = to
        items.clear()
        next = null
        grid.requestScrollToItem(0)
    }

    internal suspend fun loadChoices(api: KobblerApi) {
        if (choices.genres.isEmpty()) attempt { choices = api.getTitleChoices() }
    }

    internal fun learn(what: Lookup, found: List<NamedChoice>) {
        names = names + found.associate { (what to it.id) to it.name }
    }

    /** A row on Home narrows by ids alone, so their names are asked for. */
    internal suspend fun loadNames(api: KobblerApi) {
        for ((what, ids) in listOf(
            Lookup.Keywords to filter.keywords + filter.withoutKeywords,
            Lookup.Studios to listOfNotNull(filter.studio),
        )) {
            val unknown = ids.filter { (what to it) !in names }
            if (unknown.isNotEmpty()) attempt { learn(what, api.namesOf(what, unknown)) }
        }
    }

    internal suspend fun load(api: KobblerApi) {
        val wanted = filter
        if (loaded == wanted) return
        loading = true
        failed = !attempt {
            val page = api.getDiscoverList(wanted)
            items.clear()
            items.addAll(page.items)
            next = page.next
            loaded = wanted
        }
        loading = false
    }

    internal suspend fun loadMore(api: KobblerApi) {
        val cursor = next ?: return
        loading = true
        // Stops here for now if it fails; scrolling away and back asks again.
        attempt {
            val page = api.getDiscoverList(filter, cursor)
            val held = items.mapTo(mutableSetOf()) { it.listKey }
            items.addAll(page.items.filter { held.add(it.listKey) })
            next = page.next
        }
        loading = false
    }

    private suspend fun attempt(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
}
