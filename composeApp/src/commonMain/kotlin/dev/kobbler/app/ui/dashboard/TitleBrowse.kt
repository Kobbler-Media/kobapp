package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Lookup
import dev.kobbler.app.data.NamedChoice
import dev.kobbler.app.data.TitleChoices
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.TitleList
import kotlinx.coroutines.CancellationException

/** A page of films and shows, what narrows it, and what it can be narrowed by. */
@Stable
abstract class TitleBrowse(start: TitleFilter) {
    var filter by mutableStateOf(start)
        private set
    internal var choices by mutableStateOf(TitleChoices())
        private set
    internal var choicesAsked by mutableStateOf(false)
        private set
    internal var names by mutableStateOf(emptyMap<Pair<Lookup, Int>, String>())
        private set

    protected abstract fun onNarrowed()

    internal fun narrow(to: TitleFilter) {
        if (to == filter) return
        filter = to
        onNarrowed()
    }

    internal suspend fun loadChoices(api: KobblerApi) {
        if (choices.genres.isEmpty()) attempt { choices = api.getTitleChoices() }
        choicesAsked = true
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

    protected suspend fun attempt(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
}

/** What the Discover page is narrowed to and how far down it is, kept while a title is open. */
@Stable
class DiscoverBrowse : TitleBrowse(TitleFilter(TitleList.Everything)) {
    internal val list = LazyListState()

    override fun onNarrowed() = list.requestScrollToItem(0)
}
