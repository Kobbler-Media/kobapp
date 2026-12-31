package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import dev.kobbler.app.data.EpisodePage
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.continuingFrom
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.detail.tvshow.EpisodeDetailScreen
import dev.kobbler.kobplayer.Player

/** An episode's own page: the show's player, holding this episode as the one to continue from. */
@Composable
fun InlineEpisodePlayer(
    page: EpisodePage,
    api: KobblerApi,
    formFactor: FormFactor,
    player: Player?,
    gps: GlobalPlayerState,
    onBack: () -> Unit,
    onOpenShow: () -> Unit,
    onOpenEpisode: (String) -> Unit,
) {
    val id = page.episode.id ?: return
    key(id) {
        val show = remember(page) { page.show.continuingFrom(id) }
        ShowPlayer(show, api, player, gps, autoPlay = false) { playback ->
            EpisodeDetailScreen(
                page = remember(page, playback.show) { page.copy(show = playback.show) },
                api = api,
                formFactor = formFactor,
                onBack = onBack,
                onPlay = { playback.play(page.seasonIdx, page.episodeIdx, false) },
                onOpenShow = onOpenShow,
                onOpenEpisode = onOpenEpisode,
                outlook = playback.outlook,
                onStreams = playback.pickStream?.let { pick -> { pick(id, false) } },
                onWatchedChanged = { watched -> gps.noteWatched(id, watched) },
            )
        }
    }
}
