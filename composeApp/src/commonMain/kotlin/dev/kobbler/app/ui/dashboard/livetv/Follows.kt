package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LiveFollow
import dev.kobbler.app.data.LiveFollowAiring
import dev.kobbler.app.ui.components.Async
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.components.rememberCached
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val FollowsKey = "livetv-follows"
private const val AiringsKey = "livetv-follow-airings"
private const val PendingId = ""

/** Sent but not yet named by the server, so there is nothing to delete it by. */
private val LiveFollow.isPending get() = id == PendingId

/** The shows and teams this viewer follows. A star answers at once and is put back if the server refuses. */
@Stable
internal class Follows(private val api: KobblerApi, private val scope: CoroutineScope) {
    var items by mutableStateOf<List<LiveFollow>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    private val matcher by derivedStateOf { FollowMatcher(items) }

    fun isFollowed(title: ProgrammeTitle): Boolean = matcher.find(title) != null

    fun isFollowed(cell: GuideCell): Boolean = cell.shows.any { isFollowed(it.matchTitle) }

    fun load(saved: List<LiveFollow>) {
        items = saved
        loaded = true
    }

    fun toggle(term: String, match: String) {
        val existing = matcher.find(ProgrammeTitle(term))
        when {
            existing == null -> add(term, match)
            !existing.isPending -> remove(existing)
        }
    }

    fun remove(follow: LiveFollow) = change(items - follow) { api.removeLiveFollow(follow.id) }

    private fun add(term: String, match: String) {
        val pending = LiveFollow(PendingId, term, match)
        change(listOf(pending) + items) {
            val saved = api.addLiveFollow(term, match)
            items = items.map { if (it == pending) saved else it }
        }
    }

    private fun change(next: List<LiveFollow>, save: suspend () -> Unit) {
        val before = items
        items = next
        scope.launch {
            if (runCatching { save() }.isFailure) items = before
            DataCache.put(FollowsKey, items)
            DataCache.invalidate(AiringsKey)
        }
    }
}

@Composable
internal fun rememberFollows(api: KobblerApi): Follows {
    val scope = rememberCoroutineScope()
    val follows = remember(api) { Follows(api, scope) }
    val (saved, _) = rememberCached(FollowsKey) { api.getLiveFollows() }
    LaunchedEffect(saved) { saved.settled()?.let(follows::load) }
    return follows
}

internal fun <T> Async<List<T>>.settled(): List<T>? = when (this) {
    is Async.Ready -> value
    is Async.Loading -> null
    is Async.Error -> emptyList()
}

internal fun refreshFollowAirings() = DataCache.invalidate(AiringsKey)

/** Null until the server has answered, one way or the other. */
@Composable
internal fun rememberFollowAirings(api: KobblerApi): List<LiveFollowAiring>? {
    val (state, _) = rememberCached(AiringsKey) { api.getLiveFollowAirings() }
    return state.settled()
}
