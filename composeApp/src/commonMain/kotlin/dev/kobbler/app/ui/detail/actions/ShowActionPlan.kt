package dev.kobbler.app.ui.detail.actions

import dev.kobbler.app.ui.player.StreamOutlook
import dev.kobbler.app.ui.player.waiting
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.offline.savableOffline
import dev.kobbler.app.ui.detail.isWantedNow
import dev.kobbler.app.ui.detail.isWatchedNow
import dev.kobbler.app.ui.detail.actions.ShowAction.*
import dev.kobbler.app.ui.player.resumeRequestSeconds
import kotlinx.datetime.LocalDate

internal data class EpisodeRef(val seasonIdx: Int, val episodeIdx: Int)

internal sealed interface ShowAction {
    sealed interface OnEpisode : ShowAction {
        val at: EpisodeRef
    }
    data class Resume(override val at: EpisodeRef, val positionSeconds: Int) : OnEpisode
    data class Stream(override val at: EpisodeRef, val positionSeconds: Int) : OnEpisode
    data class Waiting(val outlook: StreamOutlook) : ShowAction
    /** [tucked] into More where there is a copy to play instead. */
    data class Streams(override val at: EpisodeRef, val tucked: Boolean = false) : OnEpisode
    data class Play(override val at: EpisodeRef) : OnEpisode
    data class Rewatch(override val at: EpisodeRef) : OnEpisode
    data class Upcoming(override val at: EpisodeRef, val airDate: LocalDate) : OnEpisode
    data class NextEpisode(override val at: EpisodeRef) : OnEpisode
    data class FromStart(override val at: EpisodeRef) : OnEpisode
    data class WantEpisode(override val at: EpisodeRef, val episodeId: String) : OnEpisode
    data object DownloadAll : ShowAction
    data object AutoDownload : ShowAction
    data object StartOver : ShowAction
    data class WantShow(val prominent: Boolean = false) : ShowAction
    data object Watchlist : ShowAction
    data object Keep : ShowAction
    data object Kids : ShowAction
}

internal data class ShowDownloads(val allHeld: Boolean, val following: Boolean)

internal data class ShowActionState(
    val show: TvShow,
    val selectedSeasonIdx: Int = 0,
    val watched: Map<String, Boolean> = emptyMap(),
    val wanted: Map<String, Boolean> = emptyMap(),
    val canPlayVideo: Boolean = true,
    val onDevice: Set<String>? = null,
    val connected: Boolean = true,
    val canWant: Boolean = false,
    val downloads: ShowDownloads? = null,
    val canStream: Boolean = false,
    val canPickStream: Boolean = false,
    val streamsOnDevice: Boolean = false,
    val outlook: StreamOutlook = StreamOutlook.Ready,
    val canKeep: Boolean = false,
    val canManageKids: Boolean = false,
)

internal fun showActions(state: ShowActionState): List<ShowAction> = with(state) {
    val online = onDevice == null
    val playable: (Episode) -> Boolean = { it.filePath != null && (onDevice == null || it.id in onDevice) }
    val unwatched: (Episode) -> Boolean = { playable(it) && !it.isWatchedNow(watched) }
    val resumeEpisode = show.continueEpisode?.let { show.episodeAt(EpisodeRef(it.seasonIdx, it.episodeIdx)) }
    val lead = if (canPlayVideo) lead(playable, unwatched) else null
    buildList {
        val streams = lead is Stream && !streamsOnDevice
        val waiting = streams && outlook.waiting
        val nothing = waiting && outlook == StreamOutlook.None
        val listed = connected && online
        if (waiting) add(Waiting(outlook)) else lead?.let(::add)
        if (lead is Stream && streams && canPickStream && !nothing) add(Streams(lead.at))
        if (listed && canWant) add(WantShow(prominent = nothing))
        if (listed) add(Watchlist)
        val wantable = resumeEpisode?.takeIf { connected && online && it.canBeWanted(canWant) && !it.isWantedNow(wanted) }
        val resumeAt = show.continueEpisode?.let { EpisodeRef(it.seasonIdx, it.episodeIdx) }
        if (wantable?.id != null && resumeAt != null) add(WantEpisode(resumeAt, wantable.id))
        if (lead is Resume || lead is Stream) {
            show.nextAfter(lead.at, playable)?.let { add(NextEpisode(it)) }
            if (lead is Resume || (lead is Stream && lead.positionSeconds > 0 && !nothing)) add(FromStart(lead.at))
        }
        val savable = show.seasons.any { s -> s.episodes.any { it.savableOffline(canStream) } }
        if (downloads != null && online && canPlayVideo && savable) {
            if (!downloads.allHeld || !downloads.following) add(DownloadAll)
            add(AutoDownload)
        }
        if (!listed) return@buildList
        val position = resumeEpisode?.let { if (it.id in watched) 0 else show.continueEpisode.positionSeconds } ?: 0
        val history = position > 0 || show.seasons.any { s -> s.episodes.any { it.id != null && it.isWatchedNow(watched) } }
        if (history && lead !is Rewatch) add(StartOver)
        if (canPickStream && !streams && lead is OnEpisode && lead !is Upcoming) add(Streams(lead.at, tucked = true))
        if (canKeep) add(Keep)
        if (canManageKids) add(Kids)
    }
}

private fun ShowActionState.lead(playable: (Episode) -> Boolean, unwatched: (Episode) -> Boolean): ShowAction? {
    show.continueEpisode?.let { resume ->
        val at = EpisodeRef(resume.seasonIdx, resume.episodeIdx)
        val episode = show.episodeAt(at) ?: return@let
        val position = if (episode.id in watched) 0 else resume.positionSeconds
        if (episode.filePath == null) return if (onDevice == null) Stream(at, position.takeIf { resumeRequestSeconds(it) != null } ?: 0) else null
        return if (resumeRequestSeconds(position) != null) Resume(at, position) else Play(at)
    }
    val pick: (List<Episode>) -> Int = { eps -> if (show.isSport) eps.indexOfLast(unwatched) else eps.indexOfFirst(unwatched) }
    show.seasons.getOrNull(selectedSeasonIdx)?.let { season ->
        pick(season.episodes).takeIf { it >= 0 }?.let { return Play(EpisodeRef(selectedSeasonIdx, it)) }
    }
    show.firstEpisode(unwatched)?.let { return Play(it) }
    upcoming()?.let { return it }
    return show.firstEpisode(playable)?.let { Rewatch(it) }
}

/** Caught up on a show still airing: Rewatch would start it over a week before the next one lands. */
private fun ShowActionState.upcoming(): Upcoming? {
    val order = show.seasons.indices.filter { show.seasons[it].number > 0 }
        .flatMap { s -> show.seasons[s].episodes.indices.map { EpisodeRef(s, it) } }
    val lastWatched = order.indexOfLast { show.episodeAt(it)!!.isWatchedNow(watched) }
    val next = order.getOrNull(lastWatched + 1) ?: return null
    val episode = show.episodeAt(next)!!
    if (episode.filePath != null) return null
    return episode.airDate?.let { Upcoming(next, it) }
}

internal fun TvShow.episodeAt(at: EpisodeRef): Episode? = seasons.getOrNull(at.seasonIdx)?.episodes?.getOrNull(at.episodeIdx)

internal fun TvShow.firstEpisode(matching: (Episode) -> Boolean): EpisodeRef? {
    val order = seasons.indices.filter { seasons[it].number > 0 } + seasons.indices.filter { seasons[it].number <= 0 }
    for (s in order) {
        val e = seasons[s].episodes.indexOfFirst(matching)
        if (e >= 0) return EpisodeRef(s, e)
    }
    return null
}

private fun TvShow.nextAfter(at: EpisodeRef, playable: (Episode) -> Boolean): EpisodeRef? {
    val episodes = seasons.getOrNull(at.seasonIdx)?.episodes ?: return null
    return (at.episodeIdx + 1 until episodes.size).firstOrNull { playable(episodes[it]) }?.let { EpisodeRef(at.seasonIdx, it) }
}
