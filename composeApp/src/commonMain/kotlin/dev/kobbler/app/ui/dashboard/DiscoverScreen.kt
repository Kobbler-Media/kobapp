package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.DiscoverRows
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.TitleList
import dev.kobbler.app.data.defaultMenu
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.LocalTopChromeOverlap
import dev.kobbler.app.ui.components.Async
import dev.kobbler.app.ui.components.BrowseHeader
import dev.kobbler.app.ui.components.ClaimEntryFocus
import dev.kobbler.app.ui.components.EmptyState
import dev.kobbler.app.ui.components.ErrorScreen
import dev.kobbler.app.ui.components.FocusEdgeSlack
import dev.kobbler.app.ui.components.PosterSkeleton
import dev.kobbler.app.ui.components.SectionHeadingSkeleton
import dev.kobbler.app.ui.components.SkeletonRail
import dev.kobbler.app.ui.components.pageGutter
import dev.kobbler.app.ui.components.rememberCached
import dev.kobbler.app.ui.components.rememberSpotlightState
import dev.kobbler.app.ui.dashboard.home.BrowseKind
import dev.kobbler.app.ui.dashboard.home.BrowseTile
import dev.kobbler.app.ui.dashboard.home.CenterFocusedPageRow
import dev.kobbler.app.ui.dashboard.home.HomePhoneRow
import dev.kobbler.app.ui.dashboard.home.HomeRow
import dev.kobbler.app.ui.dashboard.home.HomeWideRow
import dev.kobbler.app.ui.dashboard.home.browseTiles
import dev.kobbler.app.ui.dashboard.home.genreTiles
import dev.kobbler.app.ui.scrollsUnderTopChrome

private const val HeaderKey = "header"

// Networks and studios come after this many rows, so posters show without scrolling.
private const val RowsBeforeTiles = 2

private fun discoverRows(found: DiscoverRows, tiles: List<BrowseTile>): List<HomeRow> {
    fun rail(kind: BrowseKind) = tiles.filter { it.kind == kind }.takeIf { it.isNotEmpty() }?.let { HomeRow.Browse(kind, it) }
    val titles = listOfNotNull(found.forYou.takeIf { it.isNotEmpty() }?.let(HomeRow::ForYou)) +
        found.sections.filter { it.items.isNotEmpty() }.map { HomeRow.Discover("section-${it.sectionKey}", it) }
    return listOfNotNull(rail(BrowseKind.Genre)) + titles.take(RowsBeforeTiles) +
        listOfNotNull(rail(BrowseKind.Network), rail(BrowseKind.Studio)) + titles.drop(RowsBeforeTiles)
}

/** Everything there is to find outside the library, under one set of filters. */
@Composable
fun DiscoverScreen(
    browse: DiscoverBrowse,
    api: KobblerApi,
    onItemClick: (DiscoverItem) -> Unit,
    onOpenList: (TitleFilter) -> Unit,
    modifier: Modifier = Modifier,
    formFactor: FormFactor = FormFactor.Desktop,
    menu: List<MenuEntry> = defaultMenu(isKids = false),
    onSearchClick: (() -> Unit)? = null,
) {
    val accent = KobappTheme.colors.accHome
    val dimens = KobappTheme.dimens
    val phone = formFactor == FormFactor.Phone
    val gutter = pageGutter()
    val filter = browse.filter
    val filtered = filter != TitleFilter(TitleList.Everything)
    val onlyKind = filtered && filter == TitleFilter(TitleList.Everything, kind = filter.kind)
    LaunchedEffect(browse) { browse.loadChoices(api) }
    LaunchedEffect(browse, filter) { browse.loadNames(api) }

    val (state, retry) = rememberCached("discover-rows?${filter.query(null)}") { api.getDiscoverRows(filter) }
    var last by remember { mutableStateOf<DiscoverRows?>(null) }
    LaunchedEffect(state) { (state as? Async.Ready)?.let { last = it.value } }
    // Genres sit above the titles, so titles wait for them rather than being pushed down.
    val found = ((state as? Async.Ready)?.value ?: last.takeIf { state is Async.Loading }).takeIf { browse.choicesAsked }
    val rows = remember(found, filter, browse.choices, menu) {
        val tiles = when {
            !filtered -> browseTiles(browse.choices, menu)
            onlyKind -> genreTiles(browse.choices, filter.kind)
            else -> emptyList()
        }
        found?.let { discoverRows(it, tiles) }.orEmpty()
    }

    val first = rows.firstNotNullOfOrNull { it.spotlights.firstOrNull() }
    val spotlight = rememberSpotlightState(first)
    LaunchedEffect(first) { spotlight.goHome() }

    val focusedKey = remember { mutableStateOf<String?>(null) }
    val focusedRow = remember(rows) {
        derivedStateOf { rows.indexOfFirst { it.key == focusedKey.value }.let { if (it < 0) -1 else it + 1 } }
    }
    CenterFocusedPageRow(browse.list, focusedRow, topRow = 1)
    var entryPending by remember { mutableStateOf(true) }
    ClaimEntryFocus(
        entryKey = rows.firstOrNull()?.let { "${it.key}.item.0" },
        pending = entryPending,
        isContentKey = { key -> rows.any { key.startsWith("${it.key}.") } },
        onClaimed = { entryPending = false },
    )

    Box(modifier.fillMaxSize()) {
        BrowseBackdrop(spotlight, accent, browse.list, touch = phone) { key -> rows.firstOrNull { it.key == key }?.spotlights.orEmpty() }
        FocusEdgeSlack {
            LazyColumn(
                state = browse.list,
                modifier = Modifier.scrollsUnderTopChrome(browse.list).fillMaxSize(),
                contentPadding = PaddingValues(
                    start = if (phone) gutter else 0.dp,
                    end = if (phone) gutter else 0.dp,
                    top = dimens.s4 + LocalTopChromeOverlap.current,
                    bottom = dimens.s6,
                ),
                verticalArrangement = Arrangement.spacedBy(if (phone) dimens.s4 else 0.dp),
            ) {
                item(key = HeaderKey) {
                    Box(
                        Modifier
                            .padding(horizontal = if (phone) 0.dp else gutter)
                            .padding(bottom = if (phone) 0.dp else dimens.s3)
                            .onFocusChanged { if (it.hasFocus) focusedKey.value = null },
                    ) {
                        BrowseHeader(
                            title = filter.list.title,
                            accent = accent,
                            compact = phone,
                            onSearch = onSearchClick,
                            trailing = kindFilter(browse, menu),
                            secondaryRow = { DiscoverListFilters(browse, api, accent, onAddToHome = null) },
                        )
                    }
                }
                when {
                    rows.isNotEmpty() -> rows.forEach { row ->
                        item(key = row.key) {
                            Box(Modifier.alpha(if (state is Async.Loading) 0.5f else 1f)) {
                                if (phone) {
                                    HomePhoneRow(row, api, spotlight, {}, {}, onItemClick, {}, {}, {}, onOpenList)
                                } else {
                                    HomeWideRow(
                                        row = row,
                                        api = api,
                                        spotlight = spotlight,
                                        onFocused = { focusedKey.value = row.key },
                                        onContinueClick = {},
                                        onRecentClick = {},
                                        onDiscoverItemClick = onItemClick,
                                        onLiveClick = {},
                                        onUpcomingClick = {},
                                        onOpenSection = {},
                                        onSeeAll = onOpenList,
                                    )
                                }
                            }
                        }
                    }
                    state is Async.Error -> item(key = "failed") {
                        ErrorScreen("Couldn't load Discover", onRetry = retry, modifier = Modifier.fillParentMaxHeight(0.6f))
                    }
                    state is Async.Loading || !browse.choicesAsked -> item(key = "loading") { DiscoverSkeleton(Modifier.padding(start = if (phone) 0.dp else gutter)) }
                    else -> item(key = "empty") {
                        EmptyState(
                            Icons.Outlined.NewReleases,
                            if (filtered) "Nothing matches" else "Nothing to discover yet",
                            if (filtered) "Try a lower score or fewer filters." else null,
                            Modifier.fillParentMaxHeight(0.6f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverSkeleton(modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(KobappTheme.dimens.s4)) {
    repeat(2) {
        SectionHeadingSkeleton()
        SkeletonRail(KobappTheme.dimens.railGap) { repeat(10) { PosterSkeleton() } }
    }
}
