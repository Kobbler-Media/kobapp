package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import dev.kobbler.app.ui.scrollsUnderTopChrome
import dev.kobbler.app.ui.LocalTopChromeOverlap
import dev.kobbler.app.ui.components.GridSkeleton
import dev.kobbler.app.ui.PinnedHeader
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.WantedAction
import dev.kobbler.app.data.WantedItem
import dev.kobbler.app.data.WantedKind
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

enum class WantedTab(val label: String) {
    Downloads("Downloads"),
    Wanted("Wanted"),
}

private enum class WantedFilter(val label: String, val kind: WantedKind?) {
    All("All", null),
    Movies("Movies", WantedKind.Movie),
    TV("TV", WantedKind.TvSeason),
    Books("Books", WantedKind.Book),
}

private class PendingBulk(val action: WantedAction, val items: List<WantedItem>)

/**
 * Wanted and Downloads share one route and one full-width page; the header's segmented
 * control swaps between them. Two panes on a 10-foot screen left both unreadable.
 */
@Composable
fun WantedScreen(
    api: KobblerApi,
    modifier: Modifier = Modifier,
    formFactor: FormFactor = FormFactor.Desktop,
    initialTab: WantedTab = WantedTab.Downloads,
    onItemClick: (WantedItem) -> Unit = {},
    onDownloadClick: (DownloadTarget) -> Unit = {},
) {
    var tab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    val colors = KobappTheme.colors
    val tabSwitch: @Composable () -> Unit = {
        SegmentedFilter(
            options = WantedTab.entries.map { it.label },
            selectedIndex = tab.ordinal,
            modifier = Modifier.focusKeyGroup("tabs"),
            onSelected = { tab = WantedTab.entries[it] },
        )
    }

    when (tab) {
        WantedTab.Wanted -> WantedList(api, modifier, formFactor, tabSwitch, onItemClick)
        WantedTab.Downloads -> DownloadsScreen(api, modifier, formFactor, tabSwitch, onDownloadClick)
    }
}

@Composable
private fun WantedList(
    api: KobblerApi,
    modifier: Modifier,
    formFactor: FormFactor,
    tabSwitch: @Composable () -> Unit,
    onItemClick: (WantedItem) -> Unit,
) {
    val (state, retry) = rememberCached("wanted") { api.getWantedItems() }
    var selectedFilterIdx by rememberSaveable { mutableIntStateOf(0) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    var busy by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<WantedBulkReport?>(null) }
    var pending by remember { mutableStateOf<PendingBulk?>(null) }
    val scope = rememberCoroutineScope()
    val colors = KobappTheme.colors
    val dimens = KobappTheme.dimens
    val compact = formFactor == FormFactor.Phone
    val gutter = when (formFactor) {
        FormFactor.TV -> dimens.pageGutterTv
        FormFactor.Phone -> dimens.pageGutterPhone
        else -> dimens.pageGutter
    }
    val loaded = (state as? Async.Ready)?.value.orEmpty()
    val filter = WantedFilter.entries[selectedFilterIdx]
    val shown = remember(loaded, filter) { if (filter.kind == null) loaded else loaded.filter { it.kind == filter.kind } }
    val chosen = loaded.filter { it.key in selected }

    fun run(action: WantedAction, items: List<WantedItem>) {
        if (items.isEmpty()) return
        busy = true
        scope.launch {
            try {
                val result = api.bulkWanted(action, items)
                report = wantedBulkReport(action, result, items)
                val failed = result.results.filter { it.outcome == "failed" }.map { "${it.kind}:${it.id}" }.toSet()
                selected.removeAll { it !in failed }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                report = WantedBulkReport("That did not work: ${e.message ?: "the server did not answer"}", failed = true)
            }
            busy = false
        }
    }

    fun ask(action: WantedAction, items: List<WantedItem>) {
        if (action == WantedAction.Search) run(action, items) else pending = PendingBulk(action, items)
    }

    PinnedHeader(
        header = {
            Box(Modifier.padding(horizontal = gutter, vertical = dimens.s4)) {
                BrowseHeader(
                    title = "Wanted",
                    accent = colors.accWanted,
                    countLine = "${loaded.size} wanted",
                    compact = compact,
                    trailing = tabSwitch,
                    secondaryRow = {
                        Column(verticalArrangement = Arrangement.spacedBy(dimens.s2)) {
                            SegmentedFilter(
                                options = WantedFilter.entries.map { it.label },
                                selectedIndex = selectedFilterIdx,
                                onSelected = { selectedFilterIdx = it },
                            )
                            Box(Modifier.focusKeyGroup("selection")) {
                                WantedSelectionBar(
                                    selecting = selecting,
                                    chosen = chosen,
                                    allShown = shown.isNotEmpty() && shown.all { it.key in selected },
                                    canSelect = shown.isNotEmpty(),
                                    busy = busy,
                                    onStart = { selecting = true },
                                    onToggleAll = { all ->
                                        if (all) selected.removeAll { key -> shown.any { it.key == key } }
                                        else selected.addAll(shown.map { it.key }.filter { it !in selected })
                                    },
                                    onAction = { action ->
                                        ask(action, if (action == WantedAction.Cancel) chosen.filter { it.downloading } else chosen)
                                    },
                                    onDone = {
                                        selecting = false
                                        selected.clear()
                                    },
                                )
                            }
                            report?.let {
                                Text(
                                    it.message,
                                    style = KobappTheme.type.caption,
                                    color = if (it.failed) colors.err else colors.textMd,
                                )
                            }
                        }
                    },
                )
            }
        },
        modifier = modifier.fillMaxSize(),
    ) {
        AsyncContent(state, skeleton = { GridSkeleton() }, onRetry = retry) { items ->
            if (items.isEmpty()) {
                EmptyState(
                    icon = Icons.Outlined.Bookmark,
                    title = "No wanted items",
                    subtitle = "Items you want will appear here. Use Discover to find new content.",
                )
            } else {
                val gridState = rememberLazyGridState()
                FocusEdgeSlack {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = dimens.posterWidth),
                        contentPadding = PaddingValues(start = gutter, end = gutter, top = dimens.s4 + LocalTopChromeOverlap.current, bottom = dimens.s6),
                        horizontalArrangement = Arrangement.spacedBy(dimens.s3),
                        verticalArrangement = Arrangement.spacedBy(dimens.s4),
                        modifier = Modifier.scrollsUnderTopChrome(gridState).fillMaxSize(),
                    ) {
                        items(shown, key = { it.key }) { item ->
                            val accent = when (item.kind) {
                                WantedKind.Movie -> colors.accMovies
                                WantedKind.TvSeason -> colors.accTv
                                WantedKind.Book -> colors.accBooks
                            }
                            val menu = if (selecting) emptyList() else listOfNotNull(
                                CardAction("Search now", { ask(WantedAction.Search, listOf(item)) }, Icons.Outlined.Search),
                                CardAction("Stop looking", { ask(WantedAction.Unwant, listOf(item)) }, Icons.Outlined.BookmarkRemove),
                                CardAction("Cancel download", { ask(WantedAction.Cancel, listOf(item)) }, Icons.Outlined.Close).takeIf { item.downloading },
                                CardAction("Select", {
                                    selecting = true
                                    if (item.key !in selected) selected.add(item.key)
                                }, Icons.Outlined.Checklist),
                            )
                            PosterCard(
                                title = item.title,
                                imageUrl = item.coverUrl,
                                subtitle = item.subtitle,
                                accentColor = accent,
                                badge = when {
                                    item.downloading -> "Downloading"
                                    item.hasFile -> "Upgrade"
                                    else -> null
                                },
                                contextMenuItems = menu,
                                checked = if (selecting) item.key in selected else null,
                                onClick = {
                                    when {
                                        !selecting -> onItemClick(item)
                                        item.key in selected -> selected.remove(item.key)
                                        else -> selected.add(item.key)
                                    }
                                },
                                modifier = Modifier.focusKey("wanted.${item.key}"),
                            )
                        }
                    }
                }
            }
        }
    }

    pending?.let { p ->
        val one = p.items.singleOrNull()?.title
        val (title, body, confirm) = when (p.action) {
            WantedAction.Cancel -> Triple(
                if (p.items.size == 1) "Cancel 1 download?" else "Cancel ${p.items.size} downloads?",
                "The release is skipped next time and the item stays wanted, so kobbler keeps looking for another copy.",
                if (p.items.size == 1) "Cancel 1 download" else "Cancel ${p.items.size} downloads",
            )
            else -> Triple(
                if (one != null) "Stop looking for $one?" else "Stop looking for ${p.items.size} items?",
                "It comes off the wanted list and Kobload stops searching. You can want it again from its page.",
                "Stop looking",
            )
        }
        ConfirmDialog(
            title = title,
            body = body,
            confirmLabel = confirm,
            danger = true,
            onConfirm = {
                pending = null
                run(p.action, p.items)
            },
            onDismiss = { pending = null },
        )
    }
}
