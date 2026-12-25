package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.ReleaseChoices
import dev.kobbler.app.data.ReleaseFilter
import kotlinx.coroutines.CancellationException

internal val DiscoverItem.listKey: String get() = "$mediaType.$provider.$providerId"

/** One visit to New Releases. The navigation state holds it, so a title opened from the list comes back to it. */
@Stable
class NewReleasesBrowse {
    var filter by mutableStateOf(ReleaseFilter())
        private set
    internal val items = mutableStateListOf<DiscoverItem>()
    internal var choices by mutableStateOf(ReleaseChoices())
        private set
    internal var loading by mutableStateOf(true)
        private set
    internal var failed by mutableStateOf(false)
        private set
    internal var next by mutableStateOf<String?>(null)
        private set
    internal val grid = LazyGridState()
    private var loaded: ReleaseFilter? = null

    internal fun narrow(to: ReleaseFilter) {
        if (to == filter) return
        filter = to
        items.clear()
        next = null
        grid.requestScrollToItem(0)
    }

    internal suspend fun loadChoices(api: KobblerApi) {
        if (choices.genres.isEmpty()) attempt { choices = api.getNewReleaseChoices() }
    }

    internal suspend fun load(api: KobblerApi) {
        val wanted = filter
        if (loaded == wanted) return
        loading = true
        failed = !attempt {
            val page = api.getNewReleases(wanted)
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
            val page = api.getNewReleases(filter, cursor)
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
