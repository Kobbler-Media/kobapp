package dev.kobbler.app.ui.dashboard.home

import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.ui.offline.continueAvailableOffline
import dev.kobbler.app.ui.offline.continueStreams

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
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
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.Section
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.CenterFocusedItem
import dev.kobbler.app.ui.components.FocusEdgeSlack
import dev.kobbler.app.ui.components.HoldPageTop
import dev.kobbler.app.ui.components.SpotlightBackdrop
import dev.kobbler.app.ui.components.SpotlightState
import dev.kobbler.app.ui.components.WideCard
import dev.kobbler.app.ui.components.pageGutter
import dev.kobbler.app.ui.components.rememberSpotlightState
import dev.kobbler.app.ui.components.spotlight
import dev.kobbler.app.ui.components.spotlightOn
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

private val HeroBarFade = 200.dp

// Once the hero's words have scrolled off, rows sit straight on the picture; this much dim
// keeps their headings legible while the picture still follows focus.
private const val ScrolledBackdropDim = 0.6f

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
    topBar: (@Composable (transparent: Boolean) -> Unit)? = null,
) {
    val colors = KobappTheme.colors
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
    val hasSpotlight by remember(spotlight) { derivedStateOf { spotlight.shown != null } }
    // By key: a row arriving above the focused one must not send the page after its neighbour.
    val focusedKey = remember { mutableStateOf<String?>(null) }
    val firstRow = if (upNext.isNotEmpty()) 1 else 0
    val focusedRow = remember(rows, firstRow) {
        derivedStateOf {
            when (val key = focusedKey.value) {
                null -> -1
                HeroKey -> if (firstRow == 1) 0 else -1
                else -> rows.indexOfFirst { it.key == key }.let { if (it < 0) -1 else it + firstRow }
            }
        }
    }

    PrefetchBackdrops(upNext)

    val listState = rememberLazyListState()

    val upNextRow = if (upNext.isNotEmpty()) 0 else -1
    // Up Next is the row entry focus lands on, and the hero above it is the thing that
    // row is describing — hold the page at the top until focus moves past it.
    CenterFocusedPageRow(listState, focusedRow, topRow = upNextRow)

    val density = LocalDensity.current
    var topBarHeightPx by remember { mutableIntStateOf(0) }
    var viewportPx by remember { mutableIntStateOf(0) }
    var stripPx by remember { mutableIntStateOf(0) }
    var firstRowPx by remember { mutableIntStateOf(0) }
    val barFadePx = with(density) { HeroBarFade.toPx() }
    val scrolledFraction = {
        if (listState.firstVisibleItemIndex > 0) 1f
        else (listState.firstVisibleItemScrollOffset / barFadePx).coerceIn(0f, 1f)
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { viewportPx = it.height },
    ) {
        if (hasSpotlight) {
            SpotlightBackdrop(
                spotlight = { spotlight.shown },
                accent = upNext.firstOrNull()?.let { colors.accentForMediaType(it.mediaType) } ?: colors.accMovies,
                dim = { scrolledFraction() * ScrolledBackdropDim },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // TV only: on a pointer platform the hold would fight the wheel.
        HoldPageTop(hold = { tv && focusedKey.value == HeroKey }) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                // With a hero the bar floats over its backdrop; without one nothing would
                // show through, so the page starts below it instead.
                contentPadding = PaddingValues(
                    top = if (topBar != null && upNext.isEmpty()) with(density) { topBarHeightPx.toDp() } else 0.dp,
                    bottom = 36.dp,
                ),
            ) {
                if (upNext.isNotEmpty()) {
                    item(key = HeroKey) {
                        Column(Modifier.testTag(HomeHeroTag)) {
                            val heroIndex = upNext.indexOfFirst { it.mediaId == heroId.value }.coerceAtLeast(0)
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(heroHeight(viewportPx, stripPx, firstRowPx, density))
                                    .padding(start = pageGutter(), end = pageGutter(), bottom = 12.dp),
                                contentAlignment = Alignment.BottomStart,
                            ) {
                                HomeBillboard(
                                    item = upNext[heroIndex],
                                    onPlay = { upNext[heroIndex].source?.let(onContinueClick) },
                                    onDetails = { upNext[heroIndex].source?.let(onContinueDetails) },
                                    // The page-top hold covers the billboard too: it describes Up Next.
                                    onFocused = { focusedKey.value = HeroKey },
                                )
                            }
                            Box(Modifier.onSizeChanged { stripPx = it.height }) {
                                UpNextStrip(
                                    title = continueTitle(upNext),
                                    items = upNext,
                                    api = api,
                                    onHide = queue.hide,
                                    onClick = { idx -> upNext[idx].source?.let(onContinueClick) },
                                    spotlight = spotlight,
                                    onFocused = { i -> heroId.value = upNext[i].mediaId; focusedKey.value = HeroKey },
                                )
                            }
                        }
                    }
                }

                rows.forEachIndexed { i, row ->
                    item(key = row.key) {
                        Box(if (i == 0) Modifier.onSizeChanged { firstRowPx = it.height } else Modifier) {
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
            }
        }

        if (topBar != null) {
            val hasHero = upNext.isNotEmpty()
            Box(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { topBarHeightPx = it.height }
                    // Fills in as the hero scrolls away, so rows never pass under a see-through
                    // bar. Read at draw time so scrolling repaints the bar without recomposing the page.
                    .drawBehind {
                        if (!hasHero) return@drawBehind
                        drawRect(colors.bg, alpha = scrolledFraction() * 0.92f)
                    },
            ) {
                topBar(hasHero)
            }
        }
    }
}

// The stretch of backdrop above Up Next that holds the billboard: what the screen has left
// once Up Next and the first rail are on it, never less than the billboard needs and bounded
// so the page never turns into a poster.
internal val HeroMinHeight = 160.dp
internal val HeroMaxHeight = 300.dp

private fun heroHeight(viewportPx: Int, stripPx: Int, firstRowPx: Int, density: Density): Dp {
    if (viewportPx == 0 || stripPx == 0) return HeroMaxHeight
    val left = with(density) { (viewportPx - stripPx - firstRowPx).toDp() }
    return left.coerceIn(HeroMinHeight, HeroMaxHeight)
}

@Composable
private fun CenterFocusedPageRow(state: LazyListState, row: State<Int>, topRow: Int) {
    CenterFocusedItem(state, row.value, topRow = topRow)
}

@Composable
private fun UpNextStrip(
    title: String,
    items: List<UpNextItem>,
    api: KobblerApi,
    onHide: (String) -> Unit,
    spotlight: SpotlightState,
    onClick: (Int) -> Unit,
    onFocused: (Int) -> Unit,
) {
    val colors = KobappTheme.colors
    val gutter = pageGutter()
    val rail = rememberRailFocus()
    // The hero's own bottom padding already separates it; a full gap on top of that read as
    // a hole between the title and the strip.
    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp).focusKeyGroup("upnext")) {
        Text(
            title,
            color = colors.textHi,
            style = KobappTheme.type.h3,
            modifier = Modifier.padding(start = gutter),
        )
        Spacer(Modifier.height(10.dp))
        // Re-provides a spec of its own so the page-top hold, which is in force exactly
        // while this row has focus, does not also freeze its horizontal scrolling.
        FocusEdgeSlack {
            RailPager(rail.state, gutter, enabled = LocalFormFactor.current != FormFactor.TV) {
                LazyRow(
                    state = rail.state,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = gutter),
                    horizontalArrangement = Arrangement.spacedBy(KobappTheme.dimens.railGap),
                ) {
                    itemsIndexed(items) { i, item ->
                        WideCard(
                            title = item.title,
                            subtitle = item.subtitle,
                            imageUrl = item.mediaArtUrl.orEmpty(),
                            backdropUrl = item.backdropUrl,
                            progress = item.progress ?: 0f,
                            accentColor = colors.accentForMediaType(item.mediaType),
                            offline = continueAvailableOffline(item.mediaType, item.mediaId),
                            streams = continueStreams(item.mediaType, item.mediaId, item.inLibrary),
                            onClick = { onClick(i) },
                            actions = rememberUpNextActions(item, api, onHide),
                            modifier = Modifier
                                .testTag("$UpNextCardTag.$i")
                                .focusKey("item.$i", preferredEntry = i == 0)
                                .spotlightOn(spotlight) { item.spotlight() }
                                .onFocusChanged {
                                    if (it.isFocused) { rail.focused = i; onFocused(i) }
                                },
                        )
                    }
                }
            }
        }
    }
}
