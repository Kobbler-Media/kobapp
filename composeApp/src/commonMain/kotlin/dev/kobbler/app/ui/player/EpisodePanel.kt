package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.data.indexOfEpisode
import dev.kobbler.app.data.localToday
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.CenterFocusedItem
import dev.kobbler.app.ui.components.rememberArtTone
import dev.kobbler.app.ui.detail.tvshow.airDateLabel
import dev.kobbler.app.ui.player.audiobook.PanelTab
import dev.kobbler.kobfocus.LocalFocusScope
import dev.kobbler.kobplayer.ui.KeyHint

/** The show's episodes from inside the player, a season to a tab. */
@Composable
fun EpisodePanel(
    show: TvShow,
    currentEpisodeId: String?,
    accent: Color,
    formFactor: FormFactor,
    canStream: Boolean,
    onPick: (episodeId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val phone = formFactor == FormFactor.Phone
    val playingAt = remember(show, currentEpisodeId) { currentEpisodeId?.let(show.seasons::indexOfEpisode) }
    var seasonIdx by remember(show.id) { mutableIntStateOf(playingAt?.first ?: 0) }
    val season = show.seasons.getOrNull(seasonIdx)
    val episodes = season?.episodes.orEmpty()
    val currentIndex = episodes.indexOfFirst { it.id == currentEpisodeId }.takeIf { it >= 0 }
    val today = remember { localToday() }
    val tone = rememberArtTone(show.backdropUrl ?: show.posterUrl, accent)
    var stoodOn by remember { mutableStateOf<Episode?>(null) }
    val focusScope = LocalFocusScope.current
    LaunchedEffect(seasonIdx) {
        val at = episodes.getOrNull(currentIndex ?: 0)
        stoodOn = at
        if (!phone) at?.let { focusScope.restore("episodepanel.ep.${it.id ?: it.number}", maxFrames = 60) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = sidePanelWidth(formFactor, maxWidth)
        if (maxWidth - width >= 260.dp) {
            stoodOn?.let {
                EpisodeDetails(
                    show, season, it, it.id == currentEpisodeId, show.seasons.getOrNull(seasonIdx + 1), formFactor,
                    Modifier.align(Alignment.BottomStart).padding(start = if (phone) 20.dp else 36.dp, bottom = if (phone) 16.dp else 30.dp)
                        .width((maxWidth - width - if (phone) 24.dp else 48.dp).coerceAtMost(480.dp)),
                )
            }
        }
        SidePanel(
            "episodepanel", formFactor, width, onDismiss,
            Modifier.onPreviewKeyEvent { event ->
                if (phone || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> { if (seasonIdx > 0) seasonIdx-- else onDismiss(); true }
                    Key.DirectionRight -> { if (seasonIdx < show.seasons.lastIndex) seasonIdx++; true }
                    else -> false
                }
            },
            closeLabel = "Close episodes",
        ) {
            val tabs = rememberLazyListState(playingAt?.first ?: 0)
            LaunchedEffect(seasonIdx) { tabs.animateScrollToItem((seasonIdx - 1).coerceAtLeast(0)) }
            LazyRow(state = tabs, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(show.seasons, key = { _, s -> s.id ?: s.number }) { idx, s ->
                    PanelTab(if (s.number == 0) "Specials" else "Season ${s.number}", idx == seasonIdx, "season.${s.number}", { seasonIdx = idx })
                }
            }
            val rowHeight = if (phone) 62.dp else 64.dp
            val gap = 5.dp
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val list = rememberPanelListState(currentIndex, rowHeight, gap, maxHeight, seasonIdx, thumb = phone)
                var focused by remember { mutableIntStateOf(-1) }
                CenterFocusedItem(list, focused, topRow = 0)
                LazyColumn(
                    state = list,
                    verticalArrangement = Arrangement.spacedBy(gap, if (phone) Alignment.Bottom else Alignment.Top),
                    contentPadding = PaddingValues(top = if (phone) thumbListTop(currentIndex, rowHeight, gap, maxHeight) else 8.dp, bottom = if (phone) 8.dp else 24.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(episodes, key = { idx, ep -> ep.id ?: "${season?.number}:$idx" }) { idx, ep ->
                        val current = ep.id != null && ep.id == currentEpisodeId
                        val airsSoon = ep.filePath == null && ep.airDate?.let { it > today } == true
                        val playable = ep.id != null && !current && !airsSoon && (ep.filePath != null || canStream)
                        PanelRow(
                            "ep.${ep.id ?: ep.number}", preferredEntry = idx == (currentIndex ?: 0), current = current, chosen = phone && current, tint = null, height = rowHeight,
                            onFocused = { focused = idx; stoodOn = ep }, onClick = { if (playable) onPick(ep.id) }, base = tone, lead = {},
                        ) { EpisodeCard(ep, current, airsSoon, ep.airDate?.takeIf { airsSoon }?.let { airDateLabel(it, today) }, phone) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeCard(episode: Episode, current: Boolean, airsSoon: Boolean, airs: String?, phone: Boolean) {
    val colors = KobappTheme.colors
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        episode.thumbnailUrl?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxHeight().aspectRatio(if (phone) 4f / 3 else 16f / 9)) }
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            Text(
                episode.title, style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = if (airsSoon) colors.textLo else colors.textHi,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                if (current) WatchingTag(colors.accLive)
                Text(
                    listOfNotNull("E${episode.number}", airs, "Watched".takeIf { episode.isWatched && !current }, episode.duration?.takeIf { !airsSoon }).joinToString(" · "),
                    style = KobappTheme.type.caption, color = colors.textMd, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun EpisodeDetails(show: TvShow, season: Season?, episode: Episode, current: Boolean, nextSeason: Season?, formFactor: FormFactor, modifier: Modifier) {
    val colors = KobappTheme.colors
    val phone = formFactor == FormFactor.Phone
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (phone) 2.dp else 4.dp)) {
        if (!phone) episode.thumbnailUrl?.let {
            AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.padding(bottom = 8.dp).width(170.dp).aspectRatio(16f / 9).clip(RoundedCornerShape(10.dp)))
        }
        Text(show.title, style = KobappTheme.type.bodySm, color = colors.textMd, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(episode.title, style = if (phone) KobappTheme.type.h3 else KobappTheme.type.h1, color = colors.textHi, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.clearAndSetSemantics {})
        val facts = listOfNotNull(season?.let { "S${it.number} E${episode.number}" }, "watching now".takeIf { current }, episode.duration)
        if (!phone) Text(facts.joinToString(", "), style = KobappTheme.type.bodySm, color = colors.textMd, maxLines = 1)
        episode.synopsis?.let { Text(it, style = if (phone) KobappTheme.type.caption else KobappTheme.type.bodySm, color = colors.textMd, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        if (formFactor == FormFactor.TV) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val player = playerColors()
            if (!current) KeyHint("OK", "Play", player)
            if (nextSeason != null) KeyHint("Right", if (nextSeason.number == 0) "Specials" else "Season ${nextSeason.number}", player)
        }
    }
}

@Composable
private fun WatchingTag(accent: Color) {
    Text(
        "WATCHING", style = KobappTheme.type.labelSm, color = KobappTheme.colors.bg, maxLines = 1,
        modifier = Modifier.background(accent, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
    )
}
