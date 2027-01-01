package dev.kobbler.app.ui.dashboard.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.ContinueItem
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.RecentlyAddedItem
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.UpcomingItem
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.Section
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.CenterFocusedItem
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.LocalQuietPosters
import dev.kobbler.app.ui.components.PosterCard
import dev.kobbler.app.ui.components.SectionHeading
import dev.kobbler.app.ui.components.Spotlight
import dev.kobbler.app.ui.components.SpotlightState
import dev.kobbler.app.ui.components.pageGutter
import dev.kobbler.app.ui.components.spotlight
import dev.kobbler.app.ui.components.spotlightOn
import dev.kobbler.app.ui.dashboard.AddToHomeButton
import dev.kobbler.app.ui.dashboard.HomeRowAdding
import dev.kobbler.app.ui.dashboard.HomeRowOffer
import dev.kobbler.app.ui.offline.recentAvailableOffline
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

@Composable
internal fun HomeWideRow(
    row: HomeRow,
    api: KobblerApi,
    spotlight: SpotlightState,
    onFocused: () -> Unit,
    onContinueClick: (ContinueItem) -> Unit,
    onRecentClick: (RecentlyAddedItem) -> Unit,
    onDiscoverItemClick: (DiscoverItem) -> Unit,
    onLiveClick: (LiveCard) -> Unit,
    onUpcomingClick: (UpcomingItem) -> Unit,
    onOpenSection: (Section) -> Unit,
    onSeeAll: (TitleFilter) -> Unit,
    adding: HomeRowAdding? = null,
) {
    val colors = KobappTheme.colors
    val rail = rememberRailFocus()
    @Composable
    fun Modifier.card(c: Int, art: () -> Spotlight) = focusKey("item.$c")
        .spotlightOn(spotlight) { art().copy(eyebrow = row.title) }
        .onFocusChanged {
            if (it.isFocused) {
                rail.focused = c
                onFocused()
            }
        }
    val wantScope = rememberCoroutineScope()
    val whole = (row as? HomeRow.Discover)?.section?.seeAll
    val remote = LocalFormFactor.current == FormFactor.TV
    HomeRail(
        title = row.title,
        state = rail.state,
        key = row.key,
        action = if (adding != null && whole != null && !remote) { { AddToHomeButton(adding, HomeRowOffer(whole, row.title), KobButtonStyle.Bare) } } else null,
    ) {
        when (row) {
            is HomeRow.Continue -> itemsIndexed(row.queue.items) { c, item ->
                UpNextCard(
                    item, api, row.queue.hide,
                    onClick = { item.source?.let(onContinueClick) },
                    modifier = Modifier.card(c) { item.spotlight() },
                )
            }
            is HomeRow.Upcoming -> {
                itemsIndexed(row.queue.items) { c, item ->
                    UpcomingCard(item, api, row.queue.hide, onUpcomingClick, Modifier.card(c) { item.spotlight() })
                }
                if (row.calendar) item { SectionCard(Section.Calendar, onOpenSection, Modifier.card(row.queue.items.size) { Spotlight() }) }
            }
            is HomeRow.Posters -> {
                itemsIndexed(row.items) { c, item ->
                    PosterCard(
                        title = item.title,
                        imageUrl = item.imageUrl,
                        subtitle = item.subtitle,
                        accentColor = colors.accentForRecentlyAdded(item.itemType),
                        offline = recentAvailableOffline(item.itemType, item.id),
                        watched = item.watched,
                        onClick = { onRecentClick(item) },
                        modifier = Modifier
                            .then(if (row.key == RecentRowKey) Modifier.testTag("$RecentCardTag.$c") else Modifier)
                            .card(c) { item.spotlight() },
                    )
                }
                itemsIndexed(row.ends) { i, section ->
                    SectionCard(section, onOpenSection, Modifier.card(row.items.size + i) { Spotlight() })
                }
            }
            is HomeRow.Stremio -> itemsIndexed(row.items) { c, entry ->
                StremioContinueCard(
                    entry = entry,
                    onClick = { onDiscoverItemClick(entry.item) },
                    modifier = Modifier.card(c) { entry.item.spotlight() },
                )
            }
            is HomeRow.ForYou -> itemsIndexed(row.items) { c, entry ->
                ForYouCard(
                    entry = entry,
                    api = api,
                    onClick = onDiscoverItemClick,
                    modifier = Modifier.card(c) { entry.item.spotlight() },
                )
            }
            is HomeRow.Discover -> {
                itemsIndexed(row.section.items) { c, item ->
                    DiscoverPoster(
                        item = item,
                        sectionKey = row.section.sectionKey,
                        api = api,
                        wantScope = wantScope,
                        onClick = onDiscoverItemClick,
                        modifier = Modifier.card(c) { item.spotlight() },
                    )
                }
                if (whole != null) {
                    val end = row.section.items.size
                    item { SeeAllCard({ onSeeAll(whole) }, Modifier.card(end) { Spotlight() }) }
                    // In the heading it would stand in a remote's way from one row to the next.
                    if (adding != null && remote) item { AddToHomeCard(adding, HomeRowOffer(whole, row.title), Modifier.card(end + 1) { Spotlight() }) }
                }
            }
            is HomeRow.Browse -> itemsIndexed(row.tiles) { c, tile ->
                BrowseTileCard(tile, onSeeAll, Modifier.card(c) { Spotlight() })
            }
            is HomeRow.Live -> itemsIndexed(row.items) { c, item ->
                LiveCardView(item, onLiveClick, Modifier.card(c) { item.spotlight() })
            }
        }
    }
}

@Stable
internal class RailFocus(val state: LazyListState) {
    var focused by mutableIntStateOf(-1)
}

// Returns a value, so it is not restartable: a state read here would invalidate whichever
// lazy item called it. The centring read lives in its own scope instead.
@Composable
internal fun rememberRailFocus(): RailFocus {
    val state = rememberLazyListState()
    val rail = remember(state) { RailFocus(state) }
    CenterFocusedRailItem(rail)
    return rail
}

@Composable
private fun CenterFocusedRailItem(rail: RailFocus) {
    CenterFocusedItem(rail.state, rail.focused)
}

/** A heading and its cards; with a mouse to hand, the heading carries the page buttons. */
@Composable
internal fun HomeRail(title: String, state: LazyListState, key: String, action: (@Composable () -> Unit)? = null, content: LazyListScope.() -> Unit) {
    val gutter = pageGutter()
    val dimens = KobappTheme.dimens
    val pointer = LocalFormFactor.current == FormFactor.Desktop
    Column(modifier = Modifier.fillMaxWidth().padding(top = dimens.sectionGap).focusKeyGroup(key)) {
        SectionHeading(
            title = title,
            modifier = Modifier.padding(horizontal = gutter),
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    action?.invoke()
                    if (pointer) RailArrows(state)
                }
            },
        )
        Spacer(Modifier.height(dimens.s3))
        CompositionLocalProvider(LocalQuietPosters provides pointer) {
            LazyRow(
                state = state,
                modifier = Modifier.fillMaxWidth().shiftWheelScrolls(state),
                contentPadding = PaddingValues(horizontal = gutter),
                horizontalArrangement = Arrangement.spacedBy(dimens.railGap),
                content = content,
            )
        }
    }
}
