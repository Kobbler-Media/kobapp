package dev.kobbler.app.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.AddedTitle
import dev.kobbler.app.data.BulkEpisodeAction
import dev.kobbler.app.data.DiscoverDetail
import dev.kobbler.app.data.DiscoverEpisodeRef
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.RatedKind
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.offline.OfflineEngine
import dev.kobbler.app.offline.downloadEpisodes
import dev.kobbler.app.offline.downloadMovie
import dev.kobbler.app.offline.downloadShow
import dev.kobbler.app.offline.setAutoDownload
import dev.kobbler.app.platform.supportsVideoPlayback
import dev.kobbler.app.ui.offline.LocalOfflineEngine
import dev.kobbler.app.ui.offline.rememberOnline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What only a title with a place in the library can have done to it. One press gives a Discover title
 * its place, does the thing with the library's own call and lands on the library page that shows it.
 */
@Stable
internal class DiscoverLibrary(
    private val api: KobblerApi,
    private val engine: OfflineEngine?,
    private val toast: ToastState,
    private val scope: CoroutineScope,
    private val detail: () -> DiscoverDetail,
    private val onDone: (mediaId: String, seasonId: String?) -> Unit,
) {
    private var busy by mutableStateOf(false)
    private val listedSeasons get() = detail().seasons.filter { it.episodeCount != 0 }.map { it.seasonNumber }

    /** Only from a stream: a title without a place has no file either. */
    val canSave: Boolean get() = engine != null && api.canStream && supportsVideoPlayback

    val rating = MyRatingState(
        scope = scope,
        saved = { null },
        save = { stars ->
            val kind = when (detail().mediaType) {
                "tv" -> RatedKind.Show
                "book" -> RatedKind.Book
                else -> RatedKind.Movie
            }
            act("Couldn't save your rating") { api.setMyRating(kind, it.mediaId, stars) }
        },
    )

    val kids: KidsAccessState? = if (!api.canManageKids || detail().mediaType == "book") null else KidsAccessState(
        override = null,
        allowed = false,
        rating = detail().contentRating,
        scope = scope,
        setOverride = { choice ->
            act("Couldn't change Kids access") {
                if (detail().mediaType == "tv") api.setShowKidsOverride(it.mediaId, choice) else api.setMovieKidsOverride(it.mediaId, choice)
            }
        },
        resolvedAllowed = { false },
    )

    val shelf = ShelfPicker(api, toast) { name, shelfId ->
        start("Could not add it to $name") { api.addToShelf(shelfId(), it.mediaId) }
    }

    fun markFinished() = start("Could not mark it as finished") { api.setBookFinished(it.mediaId, true) }

    fun markWatched() = start("Could not mark it as watched") { api.setMovieWatched(it.mediaId, true) }

    fun saveMovie() = start("Could not save it offline") { added -> engine?.downloadMovie(api.getMovie(added.mediaId)) }

    fun saveAll() = withShow("Could not save the episodes offline") { downloadShow(it, fromStream = true) }

    fun saveNew() = withShow("Could not follow its new episodes") { setAutoDownload(it, on = true, fromStream = true) }

    fun wantMissing() = start("Could not want the missing episodes", listedSeasons) { api.wantAllMissingEpisodes(it.mediaId) }

    fun markSeasonWatched(season: Int) = start("Could not mark the season as watched", listOf(season)) { added ->
        api.bulkEpisodes(added.season(season).episodes.map { it.id }, BulkEpisodeAction.MarkWatched)
    }

    fun saveSeason(season: Int) = start("Could not save the season offline", listOf(season)) { added ->
        val show = api.getShow(added.mediaId)
        engine?.downloadEpisodes(show, show.seasons.filter { it.number == season }.flatMap { it.episodes }, fromStream = true)
    }

    fun markWatched(episode: DiscoverEpisodeRef) = start("Could not mark it as watched", listOf(episode.season)) { added ->
        api.setEpisodeWatched(added.episodeId(episode), true)
    }

    fun markEarlierWatched(episode: DiscoverEpisodeRef) {
        val upToIt = (listedSeasons.filter { it in 1..episode.season } + episode.season).distinct()
        start("Could not mark the earlier episodes as watched", upToIt) { added -> api.markEarlierEpisodesWatched(added.episodeId(episode)) }
    }

    fun save(episode: DiscoverEpisodeRef) = start("Could not save it offline", listOf(episode.season)) { added ->
        val id = added.episodeId(episode)
        val show = api.getShow(added.mediaId)
        engine?.downloadEpisodes(show, show.seasons.flatMap { it.episodes }.filter { it.id == id }, fromStream = true)
    }

    /** Every season has to be there: an episode that turns up later counts as new. */
    private fun withShow(failed: String, then: OfflineEngine.(TvShow) -> Unit) =
        start(failed, listedSeasons, landOnSeason = false) { added -> engine?.then(api.getShow(added.mediaId)) }

    private fun start(failed: String, seasons: List<Int> = emptyList(), landOnSeason: Boolean = true, then: suspend (AddedTitle) -> Unit) {
        scope.launch { act(failed, seasons, landOnSeason, then) }
    }

    /** False once the viewer has been told why it did not happen. */
    private suspend fun act(
        failed: String,
        seasons: List<Int> = emptyList(),
        landOnSeason: Boolean = true,
        then: suspend (AddedTitle) -> Unit,
    ): Boolean {
        if (busy) return false
        busy = true
        try {
            toast.show("Adding it to your library…")
            val added = attempt("Could not add it to your library") { api.addDiscoverTitle(detail(), seasons) } ?: return false
            attempt("It is in your library now. $failed") { then(added) } ?: return false
            onDone(added.mediaId, if (landOnSeason) added.seasons.lastOrNull { it.number == seasons.lastOrNull() }?.id else null)
            return true
        } finally {
            busy = false
        }
    }

    private suspend fun <T : Any> attempt(failed: String, call: suspend () -> T): T? = try {
        call()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        toast.show(failed)
        null
    }
}

/** Null for whoever may not add to the library, and while offline. */
@Composable
internal fun rememberDiscoverLibrary(
    detail: DiscoverDetail,
    api: KobblerApi,
    toast: ToastState,
    onDone: (mediaId: String, seasonId: String?) -> Unit,
): DiscoverLibrary? {
    val scope = rememberCoroutineScope()
    val engine = LocalOfflineEngine.current
    val currentDetail by rememberUpdatedState(detail)
    val currentOnDone by rememberUpdatedState(onDone)
    val library = remember(api, engine, detail.provider, detail.providerId) {
        DiscoverLibrary(api, engine, toast, scope, { currentDetail }, { id, season -> currentOnDone(id, season) })
    }
    return library.takeIf { api.canWant && detail.mediaType in listOf("movie", "tv", "book") && rememberOnline() }
}
