package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlaylistRemove
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import dev.kobbler.app.data.ContinueItem
import dev.kobbler.app.data.HomeData
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.MediaType
import dev.kobbler.app.data.WatchlistEntry
import dev.kobbler.app.offline.OfflineKind
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.LocalTopChromeOverlap
import dev.kobbler.app.ui.components.Async
import dev.kobbler.app.ui.components.AsyncContent
import dev.kobbler.app.ui.components.BrowseHeader
import dev.kobbler.app.ui.components.BrowseSkeleton
import dev.kobbler.app.ui.components.CardAction
import dev.kobbler.app.ui.components.ClaimEntryFocus
import dev.kobbler.app.ui.components.FocusEdgeSlack
import dev.kobbler.app.ui.components.MediaCarousel
import dev.kobbler.app.ui.components.PosterCard
import dev.kobbler.app.ui.components.SectionHeading
import dev.kobbler.app.ui.components.Spotlight
import dev.kobbler.app.ui.components.SpotlightOnRowScroll
import dev.kobbler.app.ui.components.WideCard
import dev.kobbler.app.ui.components.pageGutter
import dev.kobbler.app.ui.components.rememberCached
import dev.kobbler.app.ui.components.rememberSpotlightState
import dev.kobbler.app.ui.components.showingBadge
import dev.kobbler.app.ui.components.spotlight
import dev.kobbler.app.ui.components.spotlightOn
import dev.kobbler.app.ui.dashboard.home.HideScope
import dev.kobbler.app.ui.dashboard.home.UpcomingCard
import dev.kobbler.app.ui.dashboard.home.accentForMediaType
import dev.kobbler.app.ui.dashboard.home.rememberUpNextActions
import dev.kobbler.app.ui.dashboard.home.rememberUpNextQueue
import dev.kobbler.app.ui.dashboard.home.rememberUpcomingQueue
import dev.kobbler.app.ui.detail.ToastOverlay
import dev.kobbler.app.ui.detail.rememberToastState
import dev.kobbler.app.ui.offline.continueAvailableOffline
import dev.kobbler.app.ui.offline.continueStreams
import dev.kobbler.app.ui.offline.isAvailableOffline
import dev.kobbler.app.ui.offline.showAvailableOffline
import dev.kobbler.app.ui.scrollsUnderTopChrome
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import kotlinx.coroutines.launch

private val WatchlistEntry.key get() = "${if (mediaType == MediaType.Movie) "movie" else "show"}-$id"

private fun WatchlistEntry.spotlight() = Spotlight(backdropUrl = null, posterUrl = imageUrl, title = title)

/** What can be watched now, what is on its way, and everything on this person's list. */
@Composable
fun WatchlistScreen(
    api: KobblerApi,
    modifier: Modifier = Modifier,
    formFactor: FormFactor = FormFactor.Desktop,
    onOpenLink: (String) -> Unit = {},
    onContinueClick: (ContinueItem) -> Unit = {},
    onSearchClick: (() -> Unit)? = null,
) {
    val (listState, retry) = rememberCached("watchlist") { api.getWatchlist() }
    val (homeState, _) = rememberCached("home") { api.getDiscover() }
    // Both rows sit above the grid, so it waits for them rather than being pushed down.
    AsyncContent(if (homeState is Async.Loading) Async.Loading else listState, skeleton = { BrowseSkeleton() }, onRetry = retry, modifier = modifier) { fetched ->
        val home = (homeState as? Async.Ready)?.value ?: HomeData()
        val toast = rememberToastState()
        val removed = remember(fetched) { mutableStateSetOf<String>() }
        val entries by remember(fetched, removed) { derivedStateOf { fetched.filterNot { it.key in removed } } }
        val remove: (WatchlistEntry) -> Unit = { entry ->
            removed += entry.key
            HideScope.launch {
                runCatching { api.removeFromWatchlist(if (entry.mediaType == MediaType.Movie) "movie" else "show", entry.id) }
                    .onSuccess { toast.show("Removed ${entry.title} from your watchlist") }
                    .onFailure {
                        removed -= entry.key
                        toast.show("Could not remove ${entry.title}")
                    }
            }
        }
        Box(Modifier.fillMaxSize()) {
            WatchlistGrid(home, entries, api, formFactor, remove, onOpenLink, onContinueClick, onSearchClick)
            ToastOverlay(toast, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun WatchlistGrid(
    home: HomeData,
    entries: List<WatchlistEntry>,
    api: KobblerApi,
    formFactor: FormFactor,
    onRemove: (WatchlistEntry) -> Unit,
    onOpenLink: (String) -> Unit,
    onContinueClick: (ContinueItem) -> Unit,
    onSearchClick: (() -> Unit)?,
) {
    val colors = KobappTheme.colors
    val dimens = KobappTheme.dimens
    val accent = colors.accHome
    val phone = formFactor == FormFactor.Phone
    val gutter = pageGutter()
    val ready = rememberUpNextQueue(home.watchNext)
    val coming = rememberUpcomingQueue(home.upcoming)

    val spotlight = rememberSpotlightState(
        ready.items.firstOrNull()?.spotlight() ?: coming.items.firstOrNull()?.spotlight() ?: entries.firstOrNull()?.spotlight(),
    )
    val pointer = spotlight.takeUnless { phone }
    val swiper = spotlight.takeIf { phone }

    val gridState = rememberLazyGridState()
    val focus = remember { BrowseFocus() }
    CenterFocusedGridRow(gridState, focus)
    var entryPending by remember { mutableStateOf(true) }
    ClaimEntryFocus(
        entryKey = when {
            ready.items.isNotEmpty() -> "ready.item.${ready.items.first().mediaId}"
            coming.items.isNotEmpty() -> "coming.item.${coming.items.first().id}"
            else -> entries.firstOrNull()?.let { "grid.${it.key}" }
        },
        pending = entryPending,
        isContentKey = { key -> listOf("ready.", "coming.", "grid.").any(key::startsWith) },
        onClaimed = { entryPending = false },
    )

    val comingIndex = 1 + (if (ready.items.isNotEmpty()) 1 else 0)
    val firstEntryIndex = comingIndex + (if (coming.items.isNotEmpty()) 1 else 0) + 1
    val topRowKey: () -> Any? = {
        when {
            ready.items.isNotEmpty() -> "ready"
            coming.items.isNotEmpty() -> "coming"
            else -> gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == firstEntryIndex }?.row
        }
    }

    var gridWidthPx by remember { mutableIntStateOf(0) }
    val railEnd = gutter + with(LocalDensity.current) {
        browseGridSlackPx(phone, gridWidthPx, gutter.roundToPx(), gutter.roundToPx(), dimens.posterWidth.roundToPx(), dimens.s3.roundToPx()).toDp()
    }

    BrowseBackdrop(spotlight, accent, gridState, phone) { key ->
        when (key) {
            "ready" -> ready.items.map { it.spotlight() }
            "coming" -> coming.items.map { it.spotlight() }
            else -> entries.filter { it.key == key }.map { it.spotlight() }
        }
    }
    FocusEdgeSlack {
        LazyVerticalGrid(
            modifier = Modifier.scrollsUnderTopChrome(gridState).fillMaxSize().onSizeChanged { gridWidthPx = it.width }.swallowUpAtTop(focus, topRowKey),
            state = gridState,
            columns = browseGridCells(dimens.posterWidth, phone),
            contentPadding = PaddingValues(start = gutter, end = gutter, top = dimens.s4 + LocalTopChromeOverlap.current, bottom = dimens.s6),
            horizontalArrangement = Arrangement.spacedBy(dimens.s3),
            verticalArrangement = Arrangement.spacedBy(dimens.s4),
        ) {
            fullWidth("header") {
                BrowseHeader(title = "Watchlist", accent = accent, compact = phone, onSearch = onSearchClick)
            }
            if (ready.items.isNotEmpty()) fullWidth("ready") {
                val row = rememberLazyListState()
                SpotlightOnRowScroll(swiper, row) { ready.items.getOrNull(it)?.spotlight() }
                WatchlistRail("Ready to watch", "ready", row, railEnd) {
                    itemsIndexed(ready.items, key = { _, item -> item.mediaId }) { i, item ->
                        WideCard(
                            title = item.title,
                            subtitle = item.subtitle,
                            imageUrl = item.mediaArtUrl.orEmpty(),
                            backdropUrl = item.backdropUrl,
                            progress = item.progress ?: 0f,
                            accentColor = colors.accentForMediaType(item.mediaType),
                            offline = continueAvailableOffline(item.mediaType, item.mediaId),
                            streams = continueStreams(item.mediaType, item.mediaId, item.inLibrary),
                            onClick = { item.source?.let(onContinueClick) },
                            actions = rememberUpNextActions(item, api, ready.hide),
                            modifier = Modifier
                                .spotlightOn(pointer) { item.spotlight() }.showingBadge(swiper, item.spotlight())
                                .focusKey("item.${item.mediaId}", preferredEntry = i == 0)
                                .onFocusChanged { if (it.isFocused) { focus.lazyIndex = 1; focus.rowKey = "ready" } },
                        )
                    }
                }
            }
            if (coming.items.isNotEmpty()) fullWidth("coming") {
                val row = rememberLazyListState()
                SpotlightOnRowScroll(swiper, row) { coming.items.getOrNull(it)?.spotlight() }
                WatchlistRail("Coming up", "coming", row, railEnd) {
                    itemsIndexed(coming.items, key = { _, item -> item.id }) { i, item ->
                        UpcomingCard(
                            item, api, coming.hide, { onOpenLink(it.link) },
                            Modifier
                                .spotlightOn(pointer) { item.spotlight() }.showingBadge(swiper, item.spotlight())
                                .focusKey("item.${item.id}", preferredEntry = ready.items.isEmpty() && i == 0)
                                .onFocusChanged { if (it.isFocused) { focus.lazyIndex = comingIndex; focus.rowKey = "coming" } },
                        )
                    }
                }
            }
            fullWidth("listed") {
                if (entries.isEmpty()) {
                    Text(
                        "Add a movie or show to your watchlist to keep it here.",
                        style = KobappTheme.type.body,
                        color = colors.textLo,
                    )
                } else {
                    SectionHeading(title = "On your watchlist", accent = accent)
                }
            }
            itemsIndexed(entries, key = { _, entry -> entry.key }) { i, entry ->
                val actions = remember(entry, onRemove) {
                    listOf(CardAction("Remove from watchlist", { onRemove(entry) }, Icons.Outlined.PlaylistRemove))
                }
                PosterCard(
                    title = entry.title,
                    imageUrl = entry.imageUrl,
                    subtitle = entry.subtitle,
                    accentColor = colors.accentForMediaType(entry.mediaType),
                    offline = if (entry.mediaType == MediaType.Movie) isAvailableOffline(OfflineKind.Movie, entry.id) else showAvailableOffline(entry.id),
                    onClick = { onOpenLink(entry.link) },
                    contextMenuItems = actions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .spotlightOn(pointer) { entry.spotlight() }.showingBadge(swiper, entry.spotlight())
                        .focusKey("grid.${entry.key}", preferredEntry = ready.items.isEmpty() && coming.items.isEmpty() && i == 0)
                        .browseCell(focus, entry.key, entry.title, firstEntryIndex + i, gridState),
                )
            }
        }
    }
}

private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun WatchlistRail(title: String, key: String, row: LazyListState, bleedEnd: Dp, cards: LazyListScope.() -> Unit) =
    MediaCarousel(title = title, accentColor = KobappTheme.colors.accHome, rowState = row, bleedEnd = bleedEnd, modifier = Modifier.focusKeyGroup(key), content = cards)
