package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.SearchSuggestion
import dev.kobbler.app.data.TitleChoices
import dev.kobbler.app.data.TitleNarrow
import dev.kobbler.app.data.WallItem

/**
 * What the search page shows, kept by whoever outlives it. Opening a result takes the page
 * out of composition, and BACK has to put the viewer on the same results, at the same
 * place, without fetching them again.
 */
class SearchSession {
    /** The last wall answered, which stays up until the next one is. */
    internal var wall by mutableStateOf<List<WallItem>?>(null)
    internal var wallKey by mutableStateOf<SearchKey?>(null)

    /** What slower sources brought, in the order they answered: a late one only ever lands at the end. */
    internal val late = mutableStateListOf<LateResults>()
    internal val failures = mutableStateMapOf<SearchSource, String>()
    internal var suggestions by mutableStateOf<List<SearchSuggestion>>(emptyList())
    internal var suggestionsKey: Pair<String, SearchScope>? = null
    internal var narrow by mutableStateOf(TitleNarrow())
    internal var choices by mutableStateOf<TitleChoices?>(null)
    internal var popular by mutableStateOf<List<DiscoverItem>>(emptyList())
    internal var popularKey: TitleNarrow? = null
    internal var key by mutableStateOf<SearchKey?>(null)
        private set
    private val answered = mutableStateSetOf<SearchSource>()
    private var pendingReturn: SearchReturn? = null

    internal fun begin(next: SearchKey) {
        key = next
        late.clear()
        failures.clear()
        answered.clear()
    }

    internal fun owes(source: SearchSource): Boolean = source !in answered

    internal fun answer(source: SearchSource, results: LateResults? = null, failure: String? = null) {
        answered += source
        if (results != null && !results.isEmpty) late += results
        if (failure != null) failures[source] = failure
    }

    internal fun leaveFor(focusKey: String?, firstVisibleIndex: Int, firstVisibleOffset: Int) {
        pendingReturn = SearchReturn(key, focusKey, firstVisibleIndex, firstVisibleOffset)
    }

    internal fun takeReturn(key: SearchKey?): SearchReturn? =
        pendingReturn.also { pendingReturn = null }?.takeIf { it.key == key }

    fun reset() {
        pendingReturn = null
        narrow = TitleNarrow()
        clear()
    }

    internal fun clear() {
        wall = null
        wallKey = null
        key = null
        late.clear()
        failures.clear()
        answered.clear()
    }
}

internal data class SearchKey(val query: String, val narrow: TitleNarrow)

internal data class SearchReturn(val key: SearchKey?, val focusKey: String?, val index: Int, val offset: Int)
