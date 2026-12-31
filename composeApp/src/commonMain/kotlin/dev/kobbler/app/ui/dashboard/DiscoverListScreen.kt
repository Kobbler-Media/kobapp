package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.TitleKind
import dev.kobbler.app.data.defaultMenu
import dev.kobbler.app.data.shows
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Async
import dev.kobbler.app.ui.components.AsyncContent
import dev.kobbler.app.ui.components.BrowseHeader
import dev.kobbler.app.ui.components.EmptyState
import dev.kobbler.app.ui.components.FocusEdgeSlack
import dev.kobbler.app.ui.components.GridSkeleton
import dev.kobbler.app.ui.components.KobBackHeader
import dev.kobbler.app.ui.components.LocalPageBackdrop
import dev.kobbler.app.ui.components.PageBackdropHost
import dev.kobbler.app.ui.components.SegmentedFilter
import dev.kobbler.app.ui.components.rememberSpotlightState
import dev.kobbler.app.ui.components.showingBadge
import dev.kobbler.app.ui.components.spotlight
import dev.kobbler.app.ui.components.spotlightOn
import dev.kobbler.app.ui.dashboard.home.DiscoverPoster
import dev.kobbler.app.ui.safeBottomPadding
import dev.kobbler.app.ui.safeTopPadding
import dev.kobbler.kobfocus.focusKey

private const val LoadAhead = 20

@Composable
internal fun DiscoverListScreen(
    browse: DiscoverListBrowse,
    api: KobblerApi,
    onBack: () -> Unit,
    onItemClick: (DiscoverItem) -> Unit,
    modifier: Modifier = Modifier,
    formFactor: FormFactor = FormFactor.Desktop,
    menu: List<MenuEntry> = defaultMenu(isKids = false),
) {
    val accent = KobappTheme.colors.accHome
    val dimens = KobappTheme.dimens
    val phone = formFactor == FormFactor.Phone
    val gutter = when (formFactor) {
        FormFactor.TV -> dimens.pageGutterTv
        FormFactor.Phone -> dimens.pageGutterPhone
        else -> dimens.pageGutter
    }
    val wantScope = rememberCoroutineScope()
    var attempt by remember { mutableIntStateOf(0) }
    var addingRow by remember { mutableStateOf(false) }
    LaunchedEffect(browse) { browse.loadChoices(api) }
    LaunchedEffect(browse, browse.filter) { browse.loadNames(api) }
    LaunchedEffect(browse, browse.filter, attempt) { browse.load(api) }

    val nearEnd by remember(browse) {
        derivedStateOf {
            val last = browse.grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            browse.next.takeIf { browse.items.isNotEmpty() && last >= browse.items.size - LoadAhead }
        }
    }
    LaunchedEffect(nearEnd) { if (nearEnd != null) browse.loadMore(api) }

    val first = browse.items.firstOrNull()?.spotlight()
    val spotlight = rememberSpotlightState(first)
    LaunchedEffect(first) { spotlight.goHome() }
    val lit by remember(spotlight) { derivedStateOf { spotlight.shown != null } }

    val page: @Composable (Modifier) -> Unit = { pageModifier ->
        if (lit) {
            BrowseBackdrop(spotlight, accent, browse.grid, touch = phone) { key ->
                browse.items.filter { it.listKey == key }.map { it.spotlight() }
            }
        }
        Column(pageModifier.fillMaxSize().safeTopPadding().safeBottomPadding()) {
            KobBackHeader(onBack, formFactor, gutter, Modifier.padding(bottom = if (phone) 0.dp else dimens.s3)) {
                BrowseHeader(
                    title = browse.filter.list.title,
                    accent = accent,
                    compact = phone,
                    trailing = if (!menu.shows("movies") || !menu.shows("tv")) null else {
                        {
                            SegmentedFilter(
                                options = TitleKind.entries.map { it.label },
                                selectedIndex = browse.filter.kind.ordinal,
                                accent = accent,
                                onSelected = { browse.narrow(browse.filter.copy(kind = TitleKind.entries[it])) },
                            )
                        }
                    },
                    secondaryRow = { DiscoverListFilters(browse, api, accent, onAddToHome = { addingRow = true }.takeIf { api.isAdmin }) },
                )
            }
            val state = when {
                browse.items.isNotEmpty() -> Async.Ready(Unit)
                browse.failed -> Async.Error("Couldn't load this list")
                browse.loading -> Async.Loading
                else -> Async.Ready(Unit)
            }
            AsyncContent(state, skeleton = { GridSkeleton() }, onRetry = { attempt++ }, modifier = Modifier.weight(1f)) {
                if (browse.items.isEmpty()) {
                    EmptyState(Icons.Outlined.NewReleases, "Nothing matches", "Try a longer period, a lower score or fewer votes.")
                    return@AsyncContent
                }
                Box(Modifier.fillMaxSize()) {
                    FocusEdgeSlack {
                        LazyVerticalGrid(
                            state = browse.grid,
                            columns = GridCells.Adaptive(dimens.posterWidth),
                            contentPadding = PaddingValues(start = gutter, end = gutter, top = dimens.s4, bottom = dimens.s6),
                            horizontalArrangement = Arrangement.spacedBy(dimens.s3),
                            verticalArrangement = Arrangement.spacedBy(dimens.s4),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(browse.items, key = { it.listKey }) { item ->
                                DiscoverPoster(
                                    item = item,
                                    sectionKey = item.mediaType,
                                    api = api,
                                    wantScope = wantScope,
                                    onClick = onItemClick,
                                    modifier = Modifier
                                        .spotlightOn(spotlight.takeUnless { phone }) { item.spotlight() }
                                        .showingBadge(spotlight.takeIf { phone }, item.spotlight())
                                        .focusKey("release.${item.listKey}"),
                                )
                            }
                        }
                    }
                    LoadingMoreIndicator({ browse.loading }, accent)
                }
            }
        }
    }
    if (addingRow) AddHomeRowDialog(browse.filter, api) { addingRow = false }
    if (LocalPageBackdrop.current == null) PageBackdropHost(modifier) { page(Modifier) } else page(modifier)
}
