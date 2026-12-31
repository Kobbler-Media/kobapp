package dev.kobbler.app.ui.dashboard.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.ContinueItem
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.RecentlyAddedItem
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.UpcomingItem
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.Section
import dev.kobbler.app.ui.components.PosterCard
import dev.kobbler.app.ui.components.SectionHeading
import dev.kobbler.app.ui.components.Spotlight
import dev.kobbler.app.ui.components.SpotlightOnRowScroll
import dev.kobbler.app.ui.components.SpotlightState
import dev.kobbler.app.ui.components.WideCard
import dev.kobbler.app.ui.components.bleedHorizontally
import dev.kobbler.app.ui.components.showingBadge
import dev.kobbler.app.ui.components.spotlight
import dev.kobbler.app.ui.navigation.PhoneRailGap
import dev.kobbler.app.ui.navigation.UpNextCardGap
import dev.kobbler.app.ui.offline.continueAvailableOffline
import dev.kobbler.app.ui.offline.continueStreams
import dev.kobbler.app.ui.offline.recentAvailableOffline

@Composable
internal fun HomePhoneRow(
    row: HomeRow,
    api: KobblerApi,
    spotlight: SpotlightState,
    onContinueClick: (ContinueItem) -> Unit,
    onRecentClick: (RecentlyAddedItem) -> Unit,
    onDiscoverItemClick: (DiscoverItem) -> Unit,
    onLiveClick: (LiveCard) -> Unit,
    onUpcomingClick: (UpcomingItem) -> Unit,
    onOpenSection: (Section) -> Unit,
    onSeeAll: (TitleFilter) -> Unit,
) {
    val colors = KobappTheme.colors
    val wantScope = rememberCoroutineScope()
    when (row) {
        is HomeRow.Continue -> PhoneRail(row.title, row.queue.items, spotlight, { it.spotlight() }, UpNextCardGap) { item ->
            WideCard(
                title = item.title,
                subtitle = item.subtitle,
                imageUrl = item.mediaArtUrl.orEmpty(),
                backdropUrl = item.backdropUrl,
                logoUrl = item.logoUrl,
                progress = item.progress ?: 0f,
                accentColor = colors.accentForMediaType(item.mediaType),
                offline = continueAvailableOffline(item.mediaType, item.mediaId),
                streams = continueStreams(item.mediaType, item.mediaId, item.inLibrary),
                onClick = { item.source?.let(onContinueClick) },
                actions = rememberUpNextActions(item, api, row.queue.hide),
                modifier = Modifier.showingBadge(spotlight, item.spotlight()),
            )
        }
        is HomeRow.Upcoming -> PhoneRail(
            row.title, row.queue.items, spotlight, { it.spotlight() }, UpNextCardGap,
            end = if (row.calendar) { { SectionCard(Section.Calendar, onOpenSection) } } else null,
        ) { item ->
            UpcomingCard(item, api, row.queue.hide, onUpcomingClick, Modifier.showingBadge(spotlight, item.spotlight()))
        }
        is HomeRow.Posters -> PhoneRail(
            row.title, row.items, spotlight, { it.spotlight() },
            end = if (row.ends.isEmpty()) null else {
                {
                    Row(horizontalArrangement = Arrangement.spacedBy(PhoneRailGap)) {
                        row.ends.forEach { SectionCard(it, onOpenSection) }
                    }
                }
            },
        ) { item ->
            PosterCard(
                title = item.title,
                imageUrl = item.imageUrl,
                subtitle = item.subtitle,
                accentColor = colors.accentForRecentlyAdded(item.itemType),
                offline = recentAvailableOffline(item.itemType, item.id),
                watched = item.watched,
                onClick = { onRecentClick(item) },
                modifier = Modifier.showingBadge(spotlight, item.spotlight()),
            )
        }
        is HomeRow.Stremio -> PhoneRail(row.title, row.items, spotlight, { it.item.spotlight() }) { entry ->
            StremioContinueCard(
                entry = entry,
                onClick = { onDiscoverItemClick(entry.item) },
                modifier = Modifier.showingBadge(spotlight, entry.item.spotlight()),
            )
        }
        is HomeRow.ForYou -> PhoneRail(row.title, row.items, spotlight, { it.item.spotlight() }) { entry ->
            ForYouCard(
                entry = entry,
                api = api,
                onClick = onDiscoverItemClick,
                modifier = Modifier.showingBadge(spotlight, entry.item.spotlight()),
            )
        }
        is HomeRow.Discover -> PhoneRail(
            row.title, row.section.items, spotlight, { it.spotlight() },
            end = row.section.seeAll?.let { whole -> { SeeAllCard({ onSeeAll(whole) }) } },
        ) { item ->
            DiscoverPoster(
                item = item,
                sectionKey = row.section.sectionKey,
                api = api,
                wantScope = wantScope,
                onClick = onDiscoverItemClick,
                modifier = Modifier.showingBadge(spotlight, item.spotlight()),
            )
        }
        is HomeRow.Browse -> PhoneRail(row.title, row.tiles, spotlight, { Spotlight() }) { tile -> BrowseTileCard(tile, onSeeAll) }
        is HomeRow.Live -> PhoneRail(row.title, row.items, spotlight, { it.spotlight() }, UpNextCardGap) { item ->
            LiveCardView(item, onLiveClick, Modifier.showingBadge(spotlight, item.spotlight()))
        }
    }
}

@Composable
private fun <T> PhoneRail(
    title: String,
    items: List<T>,
    spotlight: SpotlightState,
    spotlightOf: (T) -> Spotlight,
    gap: Dp = PhoneRailGap,
    end: (@Composable () -> Unit)? = null,
    card: @Composable (T) -> Unit,
) {
    val gutter = KobappTheme.dimens.pageGutterPhone
    Column {
        SectionHeading(title = title)
        Spacer(Modifier.height(10.dp))
        val rowState = rememberLazyListState()
        SpotlightOnRowScroll(spotlight, rowState) { items.getOrNull(it)?.let(spotlightOf) }
        LazyRow(
            state = rowState,
            modifier = Modifier.bleedHorizontally(gutter).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            items(items) { card(it) }
            if (end != null) item { end() }
        }
    }
}
