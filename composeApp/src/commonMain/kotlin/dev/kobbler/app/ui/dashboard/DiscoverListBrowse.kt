package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.KobblerApi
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
