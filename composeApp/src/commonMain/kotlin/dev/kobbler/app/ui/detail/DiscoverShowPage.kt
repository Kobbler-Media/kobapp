package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.DiscoverDetail
import dev.kobbler.app.data.DiscoverEpisode
import dev.kobbler.app.data.DiscoverEpisodeRef
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.TitleExtras
import dev.kobbler.app.data.localToday
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.OptionItem
import dev.kobbler.app.ui.components.rememberArtTone
import dev.kobbler.app.ui.detail.tvshow.UnlistedEpisodes
import dev.kobbler.app.ui.detail.tvshow.episodeList
import dev.kobbler.app.ui.detail.tvshow.setEpisodeWanted
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * A show Discover found, on the library's show page. Nothing here has history: whatever gives
 * the show a place in the library hands over to the library's own page, Resume and all.
 */
@Composable
internal fun DiscoverShowPage(
    detail: DiscoverDetail,
    api: KobblerApi,
    formFactor: FormFactor,
    accent: Color,
    onBack: () -> Unit,
    onStreamEpisode: ((DiscoverEpisodeRef) -> Unit)?,
    onStreamEpisodePick: ((DiscoverEpisodeRef) -> Unit)?,
    onWantSeason: ((Int) -> Unit)?,
    library: DiscoverLibrary?,
    toast: ToastState,
    online: TitleExtras,
    actions: @Composable (wide: Boolean, anchor: Modifier, exitDown: FocusRequester?, target: DiscoverEpisodeRef?) -> Unit,
    manage: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = KobappTheme.colors
    val episodes = remember(detail.providerId) { mutableStateMapOf<Int, List<DiscoverEpisode>>() }
    // The library id each one was given, null until the server has answered.
    val wanted = remember(detail.providerId) { mutableStateMapOf<DiscoverEpisodeRef, String?>() }
    val listed = detail.asTvShow(episodes)
    val show = listed.copy(
        seasons = listed.seasons.map { s ->
            s.copy(episodes = s.episodes.map { if (DiscoverEpisodeRef(s.number, it.number) in wanted) it.copy(wantStatus = "wanted") else it })
        },
    )
    val scope = rememberCoroutineScope()
    val setWanted: (DiscoverEpisodeRef, Boolean) -> Unit = { ref, want ->
        val id = wanted[ref]
        if (want && ref !in wanted) {
            wanted[ref] = null
            scope.launch {
                try {
                    wanted[ref] = api.wantDiscoverEpisode(detail, ref)
                    toast.show("Added to wanted")
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    wanted -= ref
                    toast.show("Could not want that episode")
                }
            }
        } else if (!want && id != null) {
            wanted -= ref
            scope.launch {
                try {
                    api.setEpisodeWanted(id, false, toast)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    wanted[ref] = id
                    toast.show("Could not stop looking for it")
                }
            }
        }
    }
    val target = detail.streamTarget(episodes)
    var selectedSeasonIdx by rememberSaveable(detail.providerId) {
        mutableStateOf(show.seasons.indexOfFirst { it.number == target?.season }.coerceAtLeast(0))
    }
    val selectedNumber = show.seasons.getOrNull(selectedSeasonIdx)?.number
    var failed by remember(detail.providerId) { mutableStateOf(emptySet<Int>()) }

    LaunchedEffect(detail.providerId, selectedNumber) {
        val n = selectedNumber ?: return@LaunchedEffect
        if (n in episodes) return@LaunchedEffect
        try {
            episodes[n] = api.getDiscoverSeason(detail.provider, detail.providerId, n)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = failed + n
        }
    }

    val today = remember { localToday() }
    val noOverrides = remember { mutableStateMapOf<String, Boolean>() }
    val refAt: (Int, Int) -> DiscoverEpisodeRef? = { s, e ->
        show.seasons.getOrNull(s)?.let { season -> season.episodes.getOrNull(e)?.let { DiscoverEpisodeRef(season.number, it.number) } }
    }

    val artTone = rememberArtTone(show.backdropUrl ?: show.posterUrl, accent)
    ShowDetailLayout(
        show = show,
        formFactor = formFactor,
        accent = accent,
        selectedSeasonIdx = selectedSeasonIdx,
        onSeasonSelected = { selectedSeasonIdx = it },
        onBack = onBack,
        modifier = modifier,
        api = api,
        online = online,
        mine = library?.rating,
        manage = manage,
        actions = { wide, anchor, exitDown -> actions(wide, anchor, exitDown, target) },
        seasonMenu = { discoverSeasonMenu(show.seasons.getOrNull(selectedSeasonIdx), accent, library, onWantSeason) },
        episodes = { seasonFocus, columns ->
            val n = selectedNumber
            when {
                n == null -> Unit
                n in failed || episodes[n]?.isEmpty() == true -> item {
                    Text(
                        "No episodes found",
                        style = KobappTheme.type.bodySm,
                        color = colors.textLo,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                n !in episodes -> item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accent, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                }
                else -> episodeList(
                    season = show.seasons[selectedSeasonIdx],
                    seasonIdx = selectedSeasonIdx,
                    accent = accent,
                    artTone = artTone,
                    fallbackArt = show.backdropUrl ?: show.posterUrl,
                    currentEpisodeId = null,
                    api = null,
                    watchedOverrides = noOverrides,
                    wantOverrides = noOverrides,
                    onPlayEpisode = { s, e, _ -> refAt(s, e)?.let { onStreamEpisode?.invoke(it) } },
                    onStreamEpisode = onStreamEpisode?.let { stream -> { s, e -> refAt(s, e)?.let(stream) } },
                    onStreamEpisodePick = onStreamEpisodePick?.let { pick -> { s, e -> refAt(s, e)?.let(pick) } },
                    columns = columns,
                    unlisted = library?.let {
                        val at: (Episode) -> DiscoverEpisodeRef = { ep -> DiscoverEpisodeRef(n, ep.number) }
                        UnlistedEpisodes(
                            setWanted = { ep, want -> setWanted(at(ep), want) },
                            markWatched = { ep -> it.markWatched(at(ep)) },
                            markEarlier = { ep -> it.markEarlierWatched(at(ep)) },
                            save = if (it.canSave) { ep -> it.save(at(ep)) } else null,
                        )
                    },
                    seasonFocus = seasonFocus,
                    // Nothing here is held, so being unplayable says nothing about airing.
                    isUpcoming = { ep -> ep.airDate?.let { it > today } ?: false },
                )
            }
        },
        overlay = { ToastOverlay(toast, Modifier.align(Alignment.BottomCenter)) },
    )
}

private fun discoverSeasonMenu(season: Season?, accent: Color, library: DiscoverLibrary?, onWantSeason: ((Int) -> Unit)?): SeasonMenu? {
    if (season == null || library == null) return null
    val name = season.label.lowercase()
    return { close ->
        if (library.canSave) OptionItem("downloadSeason", Lucide.HardDriveDownload, "Save $name offline", accent, onClick = {
            close()
            library.saveSeason(season.number)
        })
        OptionItem("markSeasonWatched", Lucide.Eye, "Mark $name watched", accent, onClick = {
            close()
            library.markSeasonWatched(season.number)
        })
        if (onWantSeason != null) OptionItem("wantSeason", Lucide.Bookmark, "Want $name", accent, onClick = {
            close()
            onWantSeason(season.number)
        })
    }
}
