package dev.kobbler.app.ui.dashboard.iptv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import dev.kobbler.app.data.IptvEvent
import dev.kobbler.app.data.IptvGroup
import dev.kobbler.app.data.IptvSource
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.ui.components.Async
import dev.kobbler.app.ui.components.rememberCached
import dev.kobbler.app.ui.dashboard.livetv.GuideCell
import dev.kobbler.app.ui.dashboard.livetv.guideCells
import dev.kobbler.app.ui.dashboard.livetv.nowInstant
import dev.kobbler.app.ui.dashboard.livetv.refreshFollowAirings
import dev.kobbler.app.ui.dashboard.livetv.settled
import dev.kobbler.app.ui.dashboard.livetv.toShow
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val PageSize = 50
private const val AlwaysOnPage = 60
private const val SearchPauseMs = 300L
private const val EventsRefreshMs = 5 * 60_000L
private val ScheduleLength = 12.hours
private const val HeaderKey = "iptv-header"
private const val EventsKey = "iptv-events"

@Immutable
internal data class IptvHome(val favourites: List<IptvRow>, val favouriteIds: Set<String>, val groups: List<IptvGroup>)

/** One pipeline of pages: whatever is asked for next drops what an older question was still fetching. */
@Stable
internal class Paged<T>(private val key: (T) -> Any, private val load: suspend (query: String?, group: String?, offset: Int) -> Pair<List<T>, Int>) {
    var items by mutableStateOf<List<T>>(emptyList())
        private set
    var total by mutableIntStateOf(0)
        private set
    var loading by mutableStateOf(false)
        private set
    private var query: String? = null
    private var group: String? = null
    private var generation = 0
    private var next = 0
    val hasMore: Boolean get() = next < total

    suspend fun restart(query: String?, group: String?) {
        this.query = query
        this.group = group
        generation++
        append(offset = 0)
    }

    suspend fun more() {
        if (!loading && hasMore) append(next)
    }

    private suspend fun append(offset: Int) {
        val asked = generation
        loading = true
        try {
            val (page, count) = load(query, group, offset)
            if (asked != generation) return
            // The list can shift under an offset, and a row met twice is a key met twice.
            items = (if (offset == 0) page else items + page).distinctBy(key)
            next = offset + page.size
            // An empty page is the end whatever the count says, or the last row asks forever.
            total = if (page.isEmpty()) next else count
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (asked == generation && offset == 0) {
                items = emptyList()
                total = 0
            }
        } finally {
            if (asked == generation) loading = false
        }
    }
}

@Stable
internal class IptvData(private val api: KobblerApi) {
    var group by mutableStateOf<String?>(null)
    var query by mutableStateOf("")
    var matches by mutableStateOf<List<Pair<IptvSource, GuideCell>>>(emptyList())
        private set
    val channels = Paged({ it.channel.id }) { query, group, offset ->
        val page = api.getIptvChannels(search = query, category = group, kind = "channel", limit = PageSize, offset = offset)
        val listed = runCatching { api.getIptvSchedules(page.channels.map { it.id }, nowInstant() + ScheduleLength) }.getOrDefault(emptyList())
        val cells = listed.associate { it.channel.id to it.toRow().cells }
        page.channels.map { IptvRow(it, cells[it.id].orEmpty()) } to page.total
    }
    val alwaysOn = Paged({ it.title }) { query, _, offset ->
        val page = api.getIptvAlwaysOn(search = query, limit = AlwaysOnPage, offset = offset)
        page.items to page.total
    }

    suspend fun run() = coroutineScope {
        launch {
            snapshotFlow { query.trim() }.collectLatest { typed ->
                if (typed.isNotEmpty()) delay(SearchPauseMs)
                alwaysOn.restart(typed.ifEmpty { null }, group = null)
            }
        }
        launch {
            snapshotFlow { query.trim() to group }.collectLatest { (typed, group) ->
                if (typed.isNotEmpty()) delay(SearchPauseMs)
                channels.restart(typed.ifEmpty { null }, group)
            }
        }
        launch {
            snapshotFlow { query.trim() }.collectLatest { typed ->
                if (typed.isEmpty()) {
                    matches = emptyList()
                    return@collectLatest
                }
                delay(SearchPauseMs)
                val now = nowInstant()
                matches = runCatching { api.searchIptvProgrammes(typed, now - 6.hours, now + 48.hours) }.getOrDefault(emptyList())
                    .mapNotNull { found -> guideCells(listOfNotNull(found.programme.toShow())).singleOrNull()?.let { found.channel to it } }
                    .filter { (_, cell) -> cell.end > now }
                    .sortedBy { (_, cell) -> cell.start }
            }
        }
    }
}

@Composable
internal fun rememberIptvHome(api: KobblerApi): Pair<Async<IptvHome>, () -> Unit> = rememberCached(HeaderKey) {
    coroutineScope {
        val schedules = async { runCatching { api.getIptvFavouriteSchedules(nowInstant() + ScheduleLength) }.getOrDefault(emptyList()) }
        val ids = async { runCatching { api.getIptvFavourites() }.getOrDefault(emptySet()) }
        val groups = api.getIptvGroups()
        val favouriteIds = ids.await()
        val rows = schedules.await().map { it.toRow() }
        IptvHome(rows.map { it.withFavourite(favouriteIds) }, favouriteIds, groups)
    }
}

internal fun IptvRow.withFavourite(ids: Set<String>): IptvRow {
    val favourite = channel.id in ids
    return if (favourite == channel.isFavourite) this else copy(channel = channel.copy(isFavourite = favourite))
}

/** Matches start, finish and gain streams through the evening. */
@Composable
internal fun rememberIptvEvents(api: KobblerApi, active: Boolean): List<IptvEvent>? {
    val (state, refresh) = rememberCached(EventsKey) { api.getIptvEvents() }
    LaunchedEffect(active) {
        while (active) {
            delay(EventsRefreshMs)
            refresh()
            refreshFollowAirings()
        }
    }
    return state.settled()
}
