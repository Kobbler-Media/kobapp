package dev.kobbler.app.ui.dashboard

import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.offline.continueAvailableOffline
import dev.kobbler.app.ui.offline.continueStreams
import dev.kobbler.app.ui.offline.showAvailableOffline

import androidx.compose.foundation.layout.*
import dev.kobbler.app.ui.scrollsUnderTopChrome
import dev.kobbler.app.ui.LocalTopChromeOverlap
import dev.kobbler.app.ui.components.BrowseSkeleton
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.*
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.*
import dev.kobbler.app.ui.components.addUnseen
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TvShowsScreen(
    api: KobblerApi,
    sportsOnly: Boolean = false,
    modifier: Modifier = Modifier,
    formFactor: FormFactor = FormFactor.Desktop,
    onShowClick: (TvShow) -> Unit,
    onShowPlay: ((TvShow) -> Unit)? = null,
    onContinueClick: (ContinueItem) -> Unit = {},
    onSearchClick: (() -> Unit)? = null,
) {
    val shows = remember { mutableStateListOf<TvShow>() }
    var nextCursor by remember { mutableStateOf<String?>(null) }
    var prevCursor by remember { mutableStateOf<String?>(null) }
    var isLoadingMore by remember { mutableStateOf(false) }
    val kind = if (sportsOnly) LibraryKind.Sports else LibraryKind.Shows
    var filter by rememberSaveable(stateSaver = LibraryFilterSaver) { mutableStateOf(LibraryFilter()) }
    val narrow: (LibraryFilter) -> Unit = { picked ->
        if (picked != filter) {
            filter = picked
            shows.clear()
            nextCursor = null
            prevCursor = null
        }
    }
    var isReloading by remember { mutableStateOf(true) }
    // The list is a cursor window, so `shows.size` is the page, not the library. The
    // server only counts on the first page (tv.rs is_first_page), so hold on to it.
    var totalCount by remember(filter) { mutableStateOf<Long?>(null) }
    val colors = KobappTheme.colors
    val accentColor = if (sportsOnly) colors.accSports else colors.accTv

    suspend fun fetch(cursor: String? = null, direction: String? = null, around: String? = null, aroundBefore: Int? = null): PaginatedShows =
        api.getShowsList(kind, filter, cursor, direction, around, aroundBefore)

    val (state, retry) = rememberCached(filter.cacheKey(if (sportsOnly) "sports" else "tvshows")) {
        isReloading = true
        try {
            val result = fetch()
            val items = withContext(Dispatchers.Default) { api.showListToModels(result.items, filter.sort) }
            CachedPage(items, result.nextCursor, result.prevCursor, result.totalCount)
        } finally {
            isReloading = false
        }
    }

    // Not filled by the loader: a warm TTL entry skips it, and a consumer that loses the
    // in-flight race never runs one. The resolved page is the only signal both paths share.
    LaunchedEffect(state) {
        val page = (state as? Async.Ready)?.value ?: return@LaunchedEffect
        shows.clear()
        shows.addUnseen(page.items) { it.id }
        nextCursor = page.next
        prevCursor = page.prev
        totalCount = page.total
        isReloading = false
    }

    // Watch next (TV only) from cached home data
    val (homeState, _) = rememberCached("home") { api.getDiscover() }
    // Both rails sit above the grid, and each arrives on its own request. Rendering the
    // grid before they land means inserting a rail above it afterwards, which shunts the
    // whole page down under the viewer's focus. Wait for them to settle first.
    val watchNextType = if (sportsOnly) MediaType.SportsEvent else MediaType.TvShow
    // A filter is a narrower question than the rails above the grid answer.
    val narrowed = !filter.plain
    val watchNext = remember(homeState, narrowed, watchNextType) {
        if (narrowed) emptyList()
        else (homeState as? Async.Ready)?.value?.watchNext?.filter { it.mediaType == watchNextType } ?: emptyList()
    }

    // Recently added from cached dashboard data
    val (dashState, _) = rememberCached("dashboard") { api.getDashboard() }
    val recentShows = if (narrowed) {
        emptyList()
    } else if (sportsOnly) {
        (dashState as? Async.Ready)?.value?.sports ?: emptyList()
    } else {
        (dashState as? Async.Ready)?.value?.shows ?: emptyList()
    }

    // Both rails sit above the grid, and each arrives on its own request. Rendering the
    // grid before they land means inserting a rail above it afterwards, which shunts the
    // whole page down under the viewer's focus. Wait for them to settle first.
    val railsSettled = homeState !is Async.Loading && dashState !is Async.Loading

    // Alphabet letters
    var letters by remember(filter) { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(filter) {
        if (filter.lettered) try { letters = api.getLetters(kind, filter) } catch (_: Exception) {}
    }

    // Entry focus goes to the first row that actually exists, in reading order. A new
    // filter re-arms it: its dialog closes onto a selector that has just been
    // replaced and a grid still loading, which leaves the D-pad focused on nothing.
    var entryFocusPending by remember(filter) { mutableStateOf(true) }
    val continueIsEntry = watchNext.isNotEmpty()
    val recentIsEntry = !continueIsEntry && recentShows.isNotEmpty()
    val gridIsEntry = !continueIsEntry && !recentIsEntry && shows.isNotEmpty()
    val entryKey = when {
        continueIsEntry -> "watchnext.item.${watchNext.first().id}"
        recentIsEntry -> "recent.show.${recentShows.first().id}"
        gridIsEntry -> "grid.${shows.first().id}"
        narrowed && !isReloading -> FilterEntryKey
        else -> null
    }

    val touch = formFactor == FormFactor.Phone
    val spotlight = rememberSpotlightState(
        watchNext.firstOrNull()?.spotlight() ?: recentShows.firstOrNull()?.spotlight() ?: shows.firstOrNull()?.spotlight(),
    )
    val pointer = spotlight.takeUnless { touch }
    val swiper = spotlight.takeIf { touch }

    val gatedState = if (railsSettled) state else Async.Loading
    AsyncContent(gatedState, skeleton = { BrowseSkeleton() }, onRetry = retry, modifier = modifier) { _ ->
        val gridState = rememberLazyGridState()
        val scope = rememberCoroutineScope()

        // Snapshot copy: the grid's key/content lambdas run after the click handler has
        // already emptied `shows`, so indexing the live list against a captured count
        // throws IndexOutOfBounds.
        val gridShows = shows.toList()
        val totalItems = gridShows.size
        val watchNextIndex = if (watchNext.isNotEmpty()) 1 else -1
        val recentIndex = if (recentShows.isNotEmpty()) 1 + (if (watchNextIndex >= 0) 1 else 0) else -1
        // The rails, plus the grid's own heading when there is a grid to head.
        val headerCount = (if (watchNextIndex >= 0) 1 else 0) + (if (recentIndex >= 0) 1 else 0) + (if (totalItems > 0) 1 else 0)
        val topRowKey: () -> Any? = {
            if (watchNext.isNotEmpty()) "watchnext" else if (recentIndex >= 0) "recent" else
                gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == headerCount + 1 }?.row
        }

        val focus = remember { BrowseFocus() }
        CenterFocusedGridRow(gridState, focus)
        ClaimEntryFocus(
            entryKey = entryKey,
            pending = entryFocusPending,
            isContentKey = { it.startsWith("grid.") || it.startsWith("watchnext.") || it.startsWith("recent.") },
            onClaimed = { entryFocusPending = false },
        )

        // Load more forward
        val shouldLoadMore by remember {
            derivedStateOf {
                val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                val total = gridState.layoutInfo.totalItemsCount
                lastVisible >= total - 10 && !isLoadingMore && nextCursor != null
            }
        }
        LaunchedEffect(shouldLoadMore) {
            if (shouldLoadMore && nextCursor != null) {
                isLoadingMore = true
                try {
                    val result = fetch(cursor = nextCursor)
                    shows.addUnseen(api.showListToModels(result.items, filter.sort)) { it.id }
                    nextCursor = result.nextCursor
                } catch (_: Exception) {}
                isLoadingMore = false
            }
        }

        // Load more backward
        val shouldLoadPrev by remember {
            derivedStateOf {
                val firstVisible = gridState.layoutInfo.visibleItemsInfo.firstOrNull()?.index ?: Int.MAX_VALUE
                firstVisible <= headerCount + 5 && !isLoadingMore && prevCursor != null
            }
        }
        LaunchedEffect(shouldLoadPrev) {
            if (shouldLoadPrev && prevCursor != null) {
                isLoadingMore = true
                try {
                    val result = fetch(cursor = prevCursor, direction = "backward")
                    val newItems = api.showListToModels(result.items, filter.sort)
                    if (newItems.isNotEmpty()) {
                        shows.addUnseen(newItems, at = 0) { it.id }
                        prevCursor = result.prevCursor
                    } else {
                        prevCursor = null
                    }
                } catch (_: Exception) {}
                isLoadingMore = false
            }
        }

        val spacing = KobappTheme.dimens
        val compact = formFactor == FormFactor.Phone
        val gutter = when (formFactor) {
            FormFactor.TV -> spacing.pageGutterTv
            FormFactor.Phone -> spacing.pageGutterPhone
            else -> spacing.pageGutter
        }
        // 22dp letters stacked 26 deep are a pointer/D-pad affordance; on touch they are
        // under half the minimum target and cost 44dp of a 360dp screen.
        // The bar's slot is held before its letters arrive: the header ends at it, and
        // letters landing late slid the selector sideways.
        val alphabetSlot = formFactor != FormFactor.Phone && filter.lettered
        val showAlphabet = alphabetSlot && letters.isNotEmpty()
        val railEnd = if (alphabetSlot) gutter + AlphabetBarWidth else gutter
        val density = LocalDensity.current
        var gridWidthPx by remember { mutableIntStateOf(0) }
        val railBleedEnd = railEnd + with(density) {
            browseGridSlackPx(formFactor == FormFactor.Phone, gridWidthPx, gutter.roundToPx(), railEnd.roundToPx(), spacing.posterWidth.roundToPx(), spacing.s3.roundToPx()).toDp()
        }

        Box(Modifier.fillMaxSize()) {
            BrowseBackdrop(spotlight, gridState, touch) { key ->
                when (key) {
                    "watch-next" -> watchNext.map { it.spotlight() }
                    "recent" -> recentShows.map { it.spotlight() }
                    else -> gridShows.filter { it.id == key }.map { it.spotlight() }
                }
            }
            val gridFocus = remember { FocusRequester() }
            FocusEdgeSlack {
            LazyVerticalGrid(
                state = gridState,
                columns = browseGridCells(spacing.posterWidth, phone = formFactor == FormFactor.Phone),
                contentPadding = PaddingValues(
                    start = gutter, end = railEnd,
                    top = spacing.s4 + LocalTopChromeOverlap.current, bottom = spacing.s6,
                ),
                horizontalArrangement = Arrangement.spacedBy(spacing.s3),
                verticalArrangement = Arrangement.spacedBy(spacing.s4),
                modifier = Modifier.scrollsUnderTopChrome(gridState).onSizeChanged { gridWidthPx = it.width }.fillMaxSize().focusRequester(gridFocus).swallowUpAtTop(focus, topRowKey),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "header") {
                    // Fixed-size columns leave the grid's slack past the last one, and a
                    // full-span item is only as wide as the columns: the header's selector
                    // stopped short of the rails' edge, and on a phone wrapped under the title.
                    Column(Modifier.bleedHorizontally(start = 0.dp, end = railBleedEnd - railEnd)) {
                        BrowseHeader(
                            title = if (sportsOnly) "Sports" else "TV shows",
                            accent = accentColor,
                            compact = compact,
                            onSearch = onSearchClick,
                            secondaryRow = { LibraryFilterBar(kind, filter, api, accentColor, narrow) },
                        )
                        Spacer(Modifier.height(spacing.s4))
                    }
                }
                if (watchNext.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "watch-next") {
                        val watchNextRow = rememberLazyListState()
                        SpotlightOnRowScroll(swiper, watchNextRow) { watchNext.getOrNull(it)?.spotlight() }
                        MediaCarousel(
                            bleedStart = gutter,
                            bleedEnd = railBleedEnd,
                            rowState = watchNextRow,
                            title = "Continue watching",
                            modifier = Modifier.focusKeyGroup("watchnext"),
                        ) {
                            itemsIndexed(watchNext, key = { _, item -> item.id }) { idx, item ->
                                WideCard(
                                    title = item.title, subtitle = item.subtitle,
                                    imageUrl = item.imageUrl, backdropUrl = item.backdropUrl, logoUrl = item.logoUrl,
                                    progress = item.progress,
                                    accentColor = accentColor,
                                    offline = continueAvailableOffline(item.mediaType, item.id),
                                    streams = continueStreams(item.mediaType, item.id, item.inLibrary),
                                    onClick = { onContinueClick(item) },
                                    modifier = Modifier
                                        .spotlightOn(pointer) { item.spotlight() }.showingBadge(swiper, item.spotlight())
                                        .focusKey("item.${item.id}", preferredEntry = continueIsEntry && idx == 0)
                                        .onFocusChanged { if (it.isFocused) { focus.lazyIndex = watchNextIndex; focus.rowKey = "watchnext" } },
                                )
                            }
                        }
                    }
                }
                if (recentShows.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "recent") {
                        val recentShowsRow = rememberLazyListState()
                        SpotlightOnRowScroll(swiper, recentShowsRow) { recentShows.getOrNull(it)?.spotlight() }
                        MediaCarousel(
                            bleedStart = gutter,
                            bleedEnd = railBleedEnd,
                            rowState = recentShowsRow,
                            title = "Recently added",
                            modifier = Modifier.focusKeyGroup("recent"),
                        ) {
                            itemsIndexed(recentShows, key = { _, show -> show.id }) { idx, show ->
                                PosterCard(
                                    title = show.title,
                                    imageUrl = show.posterUrl,
                                    subtitle = show.network ?: "",
                                    accentColor = accentColor,
                                    offline = showAvailableOffline(show.id),
                                    watched = show.isWatched,
                                    onClick = { onShowClick(show) },
                                    contextMenuItems = rememberShowCardActions(show, api, onShowPlay),
                                    modifier = Modifier
                                        .spotlightOn(pointer) { show.spotlight() }.showingBadge(swiper, show.spotlight())
                                        .focusKey("show.${show.id}", preferredEntry = recentIsEntry && idx == 0)
                                        .onFocusChanged { if (it.isFocused) { focus.lazyIndex = recentIndex; focus.rowKey = "recent" } },
                                )
                            }
                        }
                    }
                }

                if (totalItems > 0) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "all-heading") {
                        BrowseGridHeading(
                            title = filter.heading(kind),
                            count = gridCount(totalCount, totalItems),
                            accent = accentColor,
                            modifier = Modifier.bleedHorizontally(start = 0.dp, end = railBleedEnd - railEnd),
                        )
                    }
                }

                if (totalItems == 0 && !isReloading) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                        EmptyState(
                            icon = Lucide.Radio,
                            title = when {
                                narrowed -> "Nothing matches"
                                sportsOnly -> "No leagues yet"
                                else -> "No shows yet"
                            },
                            subtitle = if (narrowed) "Try another filter." else "Titles appear here once they are in your library.",
                        )
                    }
                }

                items(totalItems, key = { gridShows[it].id }) { index ->
                    val show = gridShows[index]
                    val lazyIndex = index + headerCount + 1
                    PosterCard(
                        title = show.title,
                        subtitle = show.sortNote ?: show.network,
                        imageUrl = show.posterUrl,
                        accentColor = accentColor,
                        statusBadge = LibraryStatus.Wanted.takeIf { show.isAwaited },
                        offline = showAvailableOffline(show.id),
                        watched = show.isWatched,
                        onClick = { onShowClick(show) },
                        contextMenuItems = rememberShowCardActions(show, api, onShowPlay),
                        modifier = Modifier
                            .fillMaxWidth()
                            .spotlightOn(pointer) { show.spotlight() }.showingBadge(swiper, show.spotlight())
                            .focusKey("grid.${show.id}", preferredEntry = gridIsEntry && index == 0)
                            .browseCell(focus, show.id, show.title, lazyIndex, gridState),
                    )
                }
            }
            }

            if (showAlphabet) {
                BrowseAlphabetBar(
                    letters = letters,
                    grid = gridFocus,
                    focus = focus,
                    onLetterClick = { letter ->
                        scope.launch {
                            try {
                                val firstByLetter = api.getFirstByLetter(kind, filter, letter)
                                val result = fetch(around = firstByLetter.id, aroundBefore = LetterJumpLead)
                                val items = api.showListToModels(result.items, filter.sort)
                                shows.clear()
                                shows.addAll(items)
                                nextCursor = result.nextCursor
                                prevCursor = result.prevCursor
                                val target = items.indexOfFirst { it.id == firstByLetter.id }.coerceAtLeast(0)
                                items.getOrNull(target)?.let { focus.letterJump = LetterJump(headerCount + 1 + target, it.id) }
                            } catch (_: Exception) {}
                        }
                    },
                )
            }

            LoadingMoreIndicator({ isLoadingMore }, accentColor)
        }
    }
}
