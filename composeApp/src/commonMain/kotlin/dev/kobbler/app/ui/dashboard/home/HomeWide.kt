package dev.kobbler.app.ui.dashboard.home

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.unit.DpSize
import dev.kobbler.app.data.TitleFilter

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.HomeData
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.RecentlyAddedItem
import dev.kobbler.app.data.defaultMenu
import dev.kobbler.app.data.UpNextItem
import dev.kobbler.app.data.UpcomingItem
import dev.kobbler.app.data.ContinueItem
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.Section
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.CenterFocusedItem
import dev.kobbler.app.ui.components.FocusEdgeSlack
import dev.kobbler.app.ui.components.HoldPageTop
import dev.kobbler.app.ui.components.SpotlightLayer
import dev.kobbler.app.ui.components.SpotlightState
import dev.kobbler.app.ui.components.pageGutter
import dev.kobbler.app.ui.components.rememberSpotlightState
import dev.kobbler.app.ui.components.spotlight
import dev.kobbler.app.ui.components.spotlightOn
import dev.kobbler.app.ui.dashboard.scrolledDim
import dev.kobbler.kobfocus.LocalFocusScope
import dev.kobbler.kobfocus.focusKey

const val HomeHeroTag = "home-hero"

const val UpNextCardTag = "upnext-card"

const val RecentCardTag = "recent-card"

private const val HeroKey = "hero"

@Composable
internal fun HomeWide(
    homeData: HomeData,
    api: KobblerApi,
    onContinueClick: (ContinueItem) -> Unit,
    onRecentClick: (RecentlyAddedItem) -> Unit,
    onDiscoverItemClick: (DiscoverItem) -> Unit,
    onContinueDetails: (ContinueItem) -> Unit = {},
    onLiveClick: (LiveCard) -> Unit = {},
    onUpcomingClick: (UpcomingItem) -> Unit = {},
    onOpenSection: (Section) -> Unit = {},
    onSeeAll: (TitleFilter) -> Unit = {},
    menu: List<MenuEntry> = defaultMenu(isKids = false),
    live: List<HomeRow.Live> = emptyList(),
    topBar: (@Composable () -> Unit)? = null,
) {
    val tv = LocalFormFactor.current == FormFactor.TV
    val lead = rememberHomeLead(homeData, menu)
    val queue = lead.lead
    val upNext = queue.items
    val upcoming = rememberUpcomingQueue(homeData.upcoming)
    val rows = remember(homeData, lead, upcoming, live, menu) { homeRows(homeData, lead, upcoming, live, menu) }

    // By id, not position: returning to the page refetches and can reorder Up Next while
    // focus is restored to a hero button, which must still act on the same item. Like the
    // spotlight, read only inside the hero item so a D-pad press doesn't recompose the page.
    val heroId = rememberSaveable { mutableStateOf<String?>(null) }
    val restoredHero = Snapshot.withoutReadObservation { upNext.firstOrNull { it.mediaId == heroId.value } }

    // Read only inside the composables below that need it: as a value here, one D-pad
    // press recomposes the page and every card on it.
    val spotlight = rememberSpotlightState(
        (restoredHero ?: upNext.firstOrNull())?.spotlight() ?: rows.firstOrNull()?.spotlights?.firstOrNull(),
    )
    val opens = HomeOpens(onContinueClick, onContinueDetails, onRecentClick, onDiscoverItemClick, onLiveClick, onUpcomingClick)
    val hasHero = upNext.isNotEmpty() || rows.any { row -> row.spotlights.any { it.title != null } }
    val hasSpotlight by remember(spotlight) { derivedStateOf { spotlight.shown != null } }
    // By key: a row arriving above the focused one must not send the page after its neighbour.
    val focusedKey = remember { mutableStateOf<String?>(null) }
    val firstRow = if (hasHero) 1 else 0
    val focusedRow = remember(rows, firstRow) {
        derivedStateOf {
            when (val key = focusedKey.value) {
                null -> -1
                HeroKey -> if (firstRow == 1) 0 else -1
                else -> rows.indexOfFirst { it.key == key }.let { if (it < 0) -1 else it + firstRow }
            }
        }
    }

    val focusScope = LocalFocusScope.current
    val onHero = {
        val first = upNext.firstOrNull()
        // A new visit opens on the first title, not on the one the last visit left the hero on.
        if (first != null && focusedKey.value == null && focusScope.returnedTo == null) {
            heroId.value = first.mediaId
            spotlight.open(first.spotlight())
        }
        focusedKey.value = HeroKey
    }

    PrefetchBackdrops(upNext)

    val listState = rememberLazyListState()

    val upNextRow = if (hasHero) 0 else -1
    // The hero and Up Next, which it describes, are one block: hold the page at the top
    // until focus moves past them.
    CenterFocusedPageRow(listState, focusedRow, topRow = upNextRow)

    val density = LocalDensity.current
    var topBarHeightPx by remember { mutableIntStateOf(0) }
    val dim = scrolledDim(remember(listState) { { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset } })

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val heroHeight = wideHeroHeight(DpSize(maxWidth, maxHeight), tv)
        if (hasSpotlight) SpotlightLayer({ spotlight.shown }, dim, Modifier.fillMaxSize())

        // TV only: on a pointer platform the hold would fight the wheel.
        HoldPageTop(hold = { tv && focusedKey.value == HeroKey }) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                // With a hero the bar floats over its backdrop; without one nothing would
                // show through, so the page starts below it instead.
                contentPadding = PaddingValues(
                    top = if (topBar != null && !hasHero) with(density) { topBarHeightPx.toDp() } else 0.dp,
                    bottom = 36.dp,
                ),
            ) {
                if (hasHero) {
                    item(key = HeroKey) {
                        Column(Modifier.testTag(HomeHeroTag)) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(heroHeight)
                                    .padding(start = pageGutter(), end = pageGutter(), bottom = 8.dp),
                                contentAlignment = Alignment.BottomStart,
                            ) {
                                homeHero(spotlight.subject, upNext, heroId.value, rows, opens)?.let {
                                    // The page-top hold covers the billboard too.
                                    HomeBillboard(it, heroHeight, onFocused = onHero)
                                }
                            }
                            if (upNext.isNotEmpty()) {
                                UpNextStrip(
                                    title = continueTitle(upNext),
                                    items = upNext,
                                    api = api,
                                    onHide = queue.hide,
                                    onClick = { idx -> upNext[idx].source?.let(onContinueClick) },
                                    watching = lead.watching,
                                    onOpenSection = onOpenSection,
                                    spotlight = spotlight,
                                    onFocused = { i -> heroId.value = upNext[i].mediaId; focusedKey.value = HeroKey },
                                )
                            }
                        }
                    }
                }

                items(rows, key = { it.key }) { row ->
                    HomeWideRow(
                        row = row,
                        api = api,
                        spotlight = spotlight,
                        onFocused = { focusedKey.value = row.key },
                        onContinueClick = onContinueClick,
                        onRecentClick = onRecentClick,
                        onDiscoverItemClick = onDiscoverItemClick,
                        onLiveClick = onLiveClick,
                        onUpcomingClick = onUpcomingClick,
                        onOpenSection = onOpenSection,
                        onSeeAll = onSeeAll,
                    )
                }
            }
        }

        if (topBar != null) {
            Box(Modifier.fillMaxWidth().onSizeChanged { topBarHeightPx = it.height }) { topBar() }
        }
    }
}

/** The stretch of picture above Up next, with the floating bar over its top on a desktop. */
internal fun wideHeroHeight(page: DpSize, tv: Boolean): Dp =
    if (tv) page.height * 0.56f else minOf(64.dp + (page.width * 0.08f + 180.dp).coerceIn(300.dp, 360.dp), page.height * 0.55f)

@Composable
internal fun CenterFocusedPageRow(state: LazyListState, row: State<Int>, topRow: Int) {
    CenterFocusedItem(state, row.value, topRow = topRow)
}

@Composable
private fun UpNextStrip(
    title: String,
    items: List<UpNextItem>,
    api: KobblerApi,
    onHide: (String) -> Unit,
    watching: Boolean,
    onOpenSection: (Section) -> Unit,
    spotlight: SpotlightState,
    onClick: (Int) -> Unit,
    onFocused: (Int) -> Unit,
) {
    val rail = rememberRailFocus()
    // Re-provides a spec of its own so the page-top hold, which is in force exactly
    // while this row has focus, does not also freeze its horizontal scrolling.
    FocusEdgeSlack {
        HomeRail(title, rail.state, "upnext") {
            itemsIndexed(items) { i, item ->
                UpNextCard(
                    item, api, onHide,
                    onClick = { onClick(i) },
                    modifier = Modifier
                        .testTag("$UpNextCardTag.$i")
                        .focusKey("item.$i")
                        .spotlightOn(spotlight) { item.spotlight() }
                        .onFocusChanged {
                            if (it.isFocused) { rail.focused = i; onFocused(i) }
                        },
                )
            }
            if (watching) item {
                SectionCard(
                    Section.Watchlist, onOpenSection,
                    Modifier.focusKey("item.${items.size}").onFocusChanged { if (it.isFocused) { rail.focused = items.size; onFocused(items.lastIndex) } },
                )
            }
        }
    }
}
