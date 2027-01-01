package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.kobbler.app.data.IptvAlwaysOn
import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.data.IptvEvent
import dev.kobbler.app.data.IptvSource
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LiveFacet
import dev.kobbler.app.data.LiveFollow
import dev.kobbler.app.data.LiveFollowAiring
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.LocalTopChromeOverlap
import dev.kobbler.app.ui.PinnedHeader
import dev.kobbler.app.ui.components.AsyncContent
import dev.kobbler.app.ui.components.BrowseHeader
import dev.kobbler.app.ui.components.FocusEdgeSlack
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonSize
import dev.kobbler.app.ui.components.ListSkeleton
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.listTopFocusRoom
import dev.kobbler.app.ui.components.pageGutter
import dev.kobbler.app.ui.dashboard.home.RailArrows
import dev.kobbler.app.ui.dashboard.home.shiftWheelScrolls
import dev.kobbler.app.ui.dashboard.iptv.ArtCard
import dev.kobbler.app.ui.dashboard.iptv.EventCard
import dev.kobbler.app.ui.dashboard.iptv.IptvActions
import dev.kobbler.app.ui.dashboard.iptv.IptvData
import dev.kobbler.app.ui.dashboard.iptv.IptvFollowing
import dev.kobbler.app.ui.dashboard.iptv.IptvHome
import dev.kobbler.app.ui.dashboard.iptv.IptvLane
import dev.kobbler.app.ui.dashboard.iptv.IptvMetrics
import dev.kobbler.app.ui.dashboard.iptv.IptvPanel
import dev.kobbler.app.ui.dashboard.iptv.IptvPick
import dev.kobbler.app.ui.dashboard.iptv.IptvSearchField
import dev.kobbler.app.ui.dashboard.iptv.Paged
import dev.kobbler.app.ui.dashboard.iptv.iptvFollowing
import dev.kobbler.app.ui.dashboard.iptv.matches
import dev.kobbler.app.ui.dashboard.iptv.iptvName
import dev.kobbler.app.ui.dashboard.iptv.rememberIptvEvents
import dev.kobbler.app.ui.dashboard.iptv.rememberIptvHome
import dev.kobbler.app.ui.dashboard.iptv.toChannel
import dev.kobbler.app.ui.dashboard.iptv.withFavourite
import dev.kobbler.app.ui.dashboard.livetv.CenterFocusedRow
import dev.kobbler.app.ui.dashboard.livetv.Follows
import dev.kobbler.app.ui.dashboard.livetv.FollowsDialog
import dev.kobbler.app.ui.dashboard.livetv.GuideClock
import dev.kobbler.app.ui.dashboard.livetv.GuideFocus
import dev.kobbler.app.ui.dashboard.livetv.LiveFacetChips
import dev.kobbler.app.ui.dashboard.livetv.PanelIcon
import dev.kobbler.app.ui.dashboard.livetv.ProgrammeTitle
import dev.kobbler.app.ui.dashboard.livetv.StayAtTop
import dev.kobbler.app.ui.dashboard.livetv.guideTimeLabel
import dev.kobbler.app.ui.dashboard.livetv.parseLiveInstant
import dev.kobbler.app.ui.dashboard.livetv.rememberFollowAirings
import dev.kobbler.app.ui.dashboard.livetv.rememberFollows
import dev.kobbler.app.ui.dashboard.livetv.rememberGuideClock
import dev.kobbler.app.ui.dashboard.livetv.singleCell
import dev.kobbler.app.ui.dashboard.livetv.toFav
import dev.kobbler.app.ui.imePaddingUnlessTv
import dev.kobbler.app.ui.scrollsUnderTopChrome
import dev.kobbler.kobfocus.LocalFocusScope
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import kotlinx.coroutines.launch

// A 1080p TV is 540dp tall; below this the header drops to its compact title.
private val DenseIptvMaxHeight = 620.dp
internal const val IptvListTag = "iptv.list"

/** Matches, favourites and round-the-clock shows picked out of a provider's tens of thousands of channels. */
@Composable
fun IptvScreen(
    api: KobblerApi,
    modifier: Modifier = Modifier,
    formFactor: FormFactor = FormFactor.Desktop,
    isActive: Boolean = true,
    onChannelClick: (IptvChannel) -> Unit = {},
    onWatch: (IptvChannel) -> Unit = {},
    onSearchClick: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val (homeState, refreshHome) = rememberIptvHome(api)
    AsyncContent(homeState, skeleton = { ListSkeleton() }, onRetry = refreshHome, modifier = modifier) { home ->
        val clock = rememberGuideClock(active = isActive)
        val follows = rememberFollows(api)
        val data = remember(api) { IptvData(api) }
        LaunchedEffect(data) { data.run() }
        val events = rememberIptvEvents(api, isActive)
        val airings = rememberFollowAirings(api)
        val watch by rememberUpdatedState(onWatch)
        val open by rememberUpdatedState(onChannelClick)
        var picked by remember { mutableStateOf<IptvPick?>(null) }
        var managingFollows by remember { mutableStateOf(false) }
        val actions = remember(api) {
            IptvActions(
                onWatch = { watch(it) },
                onOpenChannel = { open(it) },
                onToggleFavourite = { channel ->
                    scope.launch {
                        runCatching {
                            if (channel.isFavourite) api.removeIptvFavourite(channel.id) else api.addIptvFavourite(channel.id)
                        }
                        refreshHome()
                    }
                },
                onMore = { picked = it },
            )
        }
        picked?.let { IptvPanel(it, clock.now, follows, actions) { picked = null } }
        if (managingFollows) FollowsDialog(follows) { managingFollows = false }

        // The header alone would take the entry focus meant for what comes first below it.
        if (events == null || airings == null || !follows.loaded) {
            ListSkeleton()
            return@AsyncContent
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val tv = formFactor == FormFactor.TV
            val dense = maxHeight < DenseIptvMaxHeight
            val dimens = KobappTheme.dimens
            val gutter = pageGutter()
            val labelWidth = (maxWidth * 0.2f).coerceIn(112.dp, 200.dp)
            PinnedHeader(
                header = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dimens.s2),
                        modifier = Modifier.zIndex(1f).padding(horizontal = gutter).padding(top = if (dense || !tv) dimens.s2 else dimens.s4, bottom = dimens.s2),
                    ) {
                        if (tv) {
                            BrowseHeader(
                                title = "IPTV",
                                accent = KobappTheme.colors.accIptv,
                                compact = dense,
                                onSearch = onSearchClick,
                                trailing = { KobButton("Following", { managingFollows = true }, Modifier.focusKey("following", entryEligible = false), size = KobButtonSize.Small, icon = Lucide.Star) },
                            )
                        } else {
                            IptvSearchField(data.query, { data.query = it }, Modifier.weight(1f))
                            PanelIcon(Lucide.Star, "Manage what you follow", KobappTheme.colors.textMd, "following") { managingFollows = true }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize().imePaddingUnlessTv(),
                solid = formFactor == FormFactor.Phone,
            ) {
                IptvList(home, data, events, airings, clock, follows, actions, if (tv) IptvMetrics.Tv else IptvMetrics.Default, gutter, labelWidth)
            }
        }
    }
}

@Composable
private fun IptvList(
    home: IptvHome,
    data: IptvData,
    events: List<IptvEvent>,
    airings: List<LiveFollowAiring>,
    clock: GuideClock,
    follows: Follows,
    actions: IptvActions,
    metrics: IptvMetrics,
    gutter: Dp,
    labelWidth: Dp,
) {
    val focusScope = LocalFocusScope.current
    val listState = rememberLazyListState()
    val focus = remember { GuideFocus() }
    CenterFocusedRow(listState, focus, topRow = 0)
    val query = data.query.trim()
    val searching = query.isNotEmpty()
    val following = iptvFollowing(events, airings) { follows.isFollowed(ProgrammeTitle(it)) }
    StayAtTop(listState, following.isEmpty)
    val shownEvents = if (searching) events.filter { it.matches(query) } else events
    val favourites = home.favourites.filter { !searching }
    val leads = if (!following.isEmpty) "following" else if (shownEvents.isNotEmpty()) "events" else "yours"

    val nearEnd by remember { derivedStateOf { (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= listState.layoutInfo.totalItemsCount - 6 } }
    LaunchedEffect(nearEnd, data.channels.items.size) { if (nearEnd) data.channels.more() }

    // Every rail comes from its own request, so what is first on the page is only known once
    // they are in; after that the viewer's own position wins.
    var entered by remember { mutableStateOf(false) }
    val ready = !data.channels.loading || favourites.isNotEmpty() || events.isNotEmpty()
    LaunchedEffect(ready) {
        if (!ready || entered) return@LaunchedEffect
        withFrameNanos { }
        entered = true
        if (data.query.isEmpty() && focusScope.save() == null) focusScope.focusFirst()
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = LocalTopChromeOverlap.current + listTopFocusRoom(), bottom = KobappTheme.dimens.s7),
        modifier = Modifier.scrollsUnderTopChrome(listState).fillMaxSize().testTag(IptvListTag),
    ) {
        var index = 0
        fun section(key: String, title: String?, detail: String? = null, content: @Composable () -> Unit) {
            val at = index++
            item(key = key) {
                Column(Modifier.focusKeyGroup(key).onFocusChanged { if (it.hasFocus) focus.lazyIndex = at }) {
                    if (title != null) IptvHeading(title, detail, gutter)
                    content()
                }
            }
        }
        if (searching) {
            section("follow", null) {
                Box(Modifier.padding(horizontal = gutter, vertical = 6.dp)) {
                    val followed = follows.isFollowed(ProgrammeTitle(query))
                    KobButton(
                        if (followed) "Following “$query”" else "Follow “$query”",
                        onClick = { follows.toggle(query, LiveFollow.Contains) },
                        modifier = Modifier.focusKey("query"),
                        size = KobButtonSize.Small,
                        icon = if (followed) Lucide.StarFilled else Lucide.Star,
                        iconTint = KobappTheme.colors.action,
                    )
                }
            }
        }
        if (!searching && !following.isEmpty) {
            section("following", null) {
                FollowingRail(following, clock, metrics, follows, actions, gutter)
            }
        }
        if (shownEvents.isNotEmpty()) {
            section("events", null) {
                Rail("Live events", "One card per match, however many streams carry it.", gutter) {
                    itemsIndexed(shownEvents, key = { _, event -> event.key }) { index, event ->
                        EventCard(event, clock, metrics, follows, "event.${event.key}", preferredEntry = index == 0 && leads == "events", onPick = { actions.play(event, clock.now) }, onMore = { actions.onMore(IptvPick.Event(event)) })
                    }
                }
            }
        }
        if (data.matches.isNotEmpty()) {
            section("matches", null) {
                Rail("On the guide", null, gutter) {
                    items(data.matches, key = { (source, cell) -> "${source.id}.${cell.id}" }) { (source, cell) ->
                        val channel = remember(source) { source.toChannel() }
                        ArtCard(
                            title = cell.title,
                            detail = "${if (cell.isOn(clock.now)) "on now" else guideTimeLabel(cell.start)}, ${iptvName(source.name)}",
                            imageUrl = cell.imageUrl, tint = cell.tint, width = metrics.artWidth, height = metrics.cardHeight,
                            focusKey = "match.${source.id}.${cell.id}",
                            followed = follows.isFollowed(cell),
                            onPick = { actions.play(channel, cell, clock.now) },
                            onMore = { actions.onMore(IptvPick.Programme(channel, cell)) },
                        )
                    }
                }
            }
        }
        if (favourites.isNotEmpty()) {
            section("yours", "Your channels") {}
            val firstFavourite = index
            itemsIndexed(favourites, key = { _, row -> "fav.${row.channel.id}" }, contentType = { _, _ -> "lane" }) { i, row ->
                IptvLane(
                    row, "fav.${row.channel.id}", clock, metrics, labelWidth, follows, actions,
                    Modifier.padding(start = gutter, bottom = 8.dp).onFocusChanged { if (it.hasFocus) focus.lazyIndex = firstFavourite + i },
                    preferredEntry = i == 0 && leads == "yours",
                )
            }
            index += favourites.size
        }
        if (data.alwaysOn.items.isNotEmpty()) {
            section("alwayson", "Always on", "Channels that play one show around the clock.") {
                AlwaysOnWall(data.alwaysOn, metrics, gutter, follows, actions)
            }
        }
        section("all", if (searching) "Channels" else "All channels", if (data.channels.total > 0) "${data.channels.total} with a guide or a name of their own." else null) {
            Box(Modifier.padding(horizontal = gutter)) {
                LiveFacetChips(
                    groupKey = "iptvfacets",
                    facets = home.groups.map { LiveFacet(it.name, it.name, it.channelCount.toInt()) },
                    selected = data.group,
                    accent = KobappTheme.colors.accIptv,
                    leading = listOf("All groups" to null),
                    onSelect = { data.group = it },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        val rows = data.channels.items
        val first = index
        itemsIndexed(rows, key = { _, row -> "ch.${row.channel.id}" }, contentType = { _, _ -> "lane" }) { i, row ->
            val shown = remember(row, home.favouriteIds) { row.withFavourite(home.favouriteIds) }
            IptvLane(
                shown, "ch.${row.channel.id}", clock, metrics, labelWidth, follows, actions,
                Modifier.padding(start = gutter, bottom = 8.dp).onFocusChanged { if (it.hasFocus) focus.lazyIndex = first + i },
            )
        }
        if (data.channels.loading) {
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = KobappTheme.colors.accIptv, modifier = Modifier.size(28.dp))
                }
            }
        } else if (rows.isEmpty()) {
            item(key = "none") {
                Text(
                    if (searching) "No channel is called that." else "No channels here. IPTV sources are set up on the server.",
                    style = KobappTheme.type.bodySm,
                    color = KobappTheme.colors.textLo,
                    modifier = Modifier.padding(horizontal = gutter, vertical = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun IptvHeading(title: String, detail: String?, gutter: Dp, trailing: @Composable () -> Unit = {}) {
    val tv = LocalFormFactor.current == FormFactor.TV
    Row(
        Modifier.padding(horizontal = gutter).padding(top = if (tv) 14.dp else 22.dp, bottom = if (tv) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = KobappTheme.rowTitle, color = KobappTheme.colors.textHi)
            if (detail != null && !tv) Text(detail, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textLo)
        }
        trailing()
    }
}

@Composable
private fun Rail(title: String, detail: String?, gutter: Dp, content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    IptvHeading(title, detail, gutter) { if (LocalFormFactor.current == FormFactor.Desktop) RailArrows(state) }
    FocusEdgeSlack {
        LazyRow(
            state = state,
            modifier = Modifier.shiftWheelScrolls(state),
            contentPadding = PaddingValues(horizontal = gutter, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
private fun FollowingRail(following: IptvFollowing, clock: GuideClock, metrics: IptvMetrics, follows: Follows, actions: IptvActions, gutter: Dp) {
    Rail("Following", "Your teams and shows, wherever they turn up.", gutter) {
        itemsIndexed(following.events, key = { _, event -> "event.${event.key}" }) { index, event ->
            EventCard(event, clock, metrics, follows, "event.${event.key}", preferredEntry = index == 0, onPick = { actions.play(event, clock.now) }, onMore = { actions.onMore(IptvPick.Event(event)) })
        }
        itemsIndexed(following.airings, key = { _, airing -> airing.key }) { index, airing ->
            val channel = remember(airing) { IptvSource(airing.channelId, airing.channelName) }
            val starts = remember(airing) { parseLiveInstant(airing.startTime) }
            val pick = remember(airing) {
                if (airing.source == LiveFollowAiring.AlwaysOn) {
                    IptvPick.Marathon(IptvAlwaysOn(airing.title, airing.imageUrl, airing.tint, channels = airing.channels.ifEmpty { listOf(channel) }))
                } else {
                    IptvPick.Programme(channel.toChannel(), airing.toFav()?.let { singleCell(it.show) })
                }
            }
            val live = airing.live || (starts != null && starts <= clock.now)
            ArtCard(
                title = airing.title,
                detail = if (pick is IptvPick.Marathon) "always on" else "${if (live) "on now" else guideTimeLabel(starts)}, ${iptvName(airing.channelName)}",
                imageUrl = airing.imageUrl, tint = airing.tint, width = metrics.artWidth, height = metrics.cardHeight,
                focusKey = "airing.${airing.key}",
                preferredEntry = index == 0 && following.events.isEmpty(),
                onPick = {
                    if (pick is IptvPick.Marathon) actions.play(pick.show)
                    else if (live) actions.onWatch(channel.toChannel())
                    else actions.onMore(pick)
                },
                onMore = { actions.onMore(pick) },
            )
        }
    }
}

@Composable
private fun AlwaysOnWall(shows: Paged<IptvAlwaysOn>, metrics: IptvMetrics, gutter: Dp, follows: Follows, actions: IptvActions) {
    val state = rememberLazyGridState()
    val nearEnd by remember { derivedStateOf { (state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= state.layoutInfo.totalItemsCount - 3 * metrics.tileRows } }
    LaunchedEffect(nearEnd, shows.items.size) { if (nearEnd) shows.more() }
    val tileHeight = metrics.tileWidth * 9 / 16
    val rows = minOf(metrics.tileRows, (shows.items.size + 1) / 2).coerceAtLeast(1)
    val gap = 8.dp
    FocusEdgeSlack {
        LazyHorizontalGrid(
            rows = GridCells.Fixed(rows),
            state = state,
            contentPadding = PaddingValues(horizontal = gutter, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
            modifier = Modifier.fillMaxWidth().height(tileHeight * rows + gap * (rows - 1) + 8.dp).shiftWheelScrolls(state),
        ) {
            items(shows.items, key = { it.title }) { show ->
                ArtCard(
                    title = show.title, detail = null, imageUrl = show.imageUrl, tint = show.tint,
                    width = metrics.tileWidth, height = tileHeight,
                    focusKey = "show.${show.title}",
                    followed = follows.isFollowed(remember(show.title) { ProgrammeTitle(show.title) }),
                    onPick = { actions.play(show) },
                    onMore = { actions.onMore(IptvPick.Marathon(show)) },
                )
            }
        }
    }
}
