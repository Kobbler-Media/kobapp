package dev.kobbler.app.ui.dashboard.home

import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.ui.offline.continueAvailableOffline
import dev.kobbler.app.ui.offline.continueStreams

import androidx.compose.foundation.background
import dev.kobbler.app.ui.scrollsUnderTopChrome
import dev.kobbler.app.ui.LocalTopChromeOverlap
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import dev.kobbler.app.ui.components.tvClickable
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.CardMenu
import dev.kobbler.app.ui.components.CardAction
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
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
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.Section
import dev.kobbler.app.ui.components.WideCard
import dev.kobbler.app.ui.components.SpotlightBackdrop
import dev.kobbler.app.ui.components.SpotlightOnRowScroll
import dev.kobbler.app.ui.components.SpotlightOnScroll
import dev.kobbler.app.ui.components.hostedBackdrop
import dev.kobbler.app.ui.components.showingBadge
import dev.kobbler.app.ui.components.StreamBadge
import dev.kobbler.app.ui.components.StripedArt
import dev.kobbler.app.ui.components.bottomItemKey
import dev.kobbler.app.ui.components.rememberSpotlightState
import dev.kobbler.app.ui.components.spotlight
import dev.kobbler.app.ui.components.bleedHorizontally
import dev.kobbler.app.ui.navigation.UpNextCardGap

@Composable
internal fun HomePhone(
    homeData: HomeData,
    api: KobblerApi,
    onContinueClick: (ContinueItem) -> Unit,
    onRecentClick: (RecentlyAddedItem) -> Unit,
    onDiscoverItemClick: (DiscoverItem) -> Unit,
    onLiveClick: (LiveCard) -> Unit = {},
    onUpcomingClick: (UpcomingItem) -> Unit = {},
    onOpenSection: (Section) -> Unit = {},
    onSeeAll: (TitleFilter) -> Unit = {},
    menu: List<MenuEntry> = defaultMenu(isKids = false),
    live: List<HomeRow.Live> = emptyList(),
) {
    val colors = KobappTheme.colors
    val gutter = KobappTheme.dimens.pageGutterPhone
    val lead = rememberHomeLead(homeData, menu)
    val queue = lead.lead
    val upcoming = rememberUpcomingQueue(homeData.upcoming)
    val rows = remember(homeData, lead, upcoming, live, menu) { homeRows(homeData, lead, upcoming, live, menu) }
    val upNext = queue.items
    val hero = upNext.firstOrNull()
    val stack = upNext.drop(1)

    val listState = rememberLazyListState()
    val spotlight = rememberSpotlightState(hero?.spotlight() ?: rows.firstOrNull()?.spotlights?.firstOrNull())
    SpotlightOnScroll(
        state = spotlight,
        position = { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset },
        atTop = { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 },
        bottomRow = {
            when (val key = listState.bottomItemKey()) {
                "hero" -> listOfNotNull(hero?.spotlight())
                "upnext-strip" -> stack.map { it.spotlight() }
                else -> rows.firstOrNull { it.key == key }?.spotlights.orEmpty()
            }
        },
    )
    val hasSpotlight by remember(spotlight) { derivedStateOf { spotlight.shown != null } }
    val fadePx = with(LocalDensity.current) { PhoneBackdropFade.toPx() }
    val backdropAccent = hero?.let { colors.accentForMediaType(it.mediaType) } ?: colors.accMovies
    // A phone's rows are narrow enough that the picture shows mostly between them, so it
    // keeps more of its strength than on a wide screen.
    val backdropDim = remember(listState, fadePx) {
        {
            val scrolled = if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / fadePx).coerceIn(0f, 1f)
            PhoneBackdropDimTop + scrolled * (PhoneBackdropDimScrolled - PhoneBackdropDimTop)
        }
    }
    val hosted = hostedBackdrop(spotlight, backdropAccent, backdropDim)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (hasSpotlight && !hosted) {
            SpotlightBackdrop(
                spotlight = { spotlight.shown },
                accent = backdropAccent,
                dim = backdropDim,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Turned sideways the page is twice as wide and half as tall: a 16:10 hero across
        // the full width would be taller than the screen.
        val heroHeight = minOf((maxWidth - gutter * 2) * (10f / 16f), maxHeight * 0.55f)
        LazyColumn(
            state = listState,
            modifier = Modifier.scrollsUnderTopChrome(listState).fillMaxSize(),
            contentPadding = PaddingValues(start = gutter, end = gutter, top = LocalTopChromeOverlap.current, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (hero != null) {
                item(key = "hero") {
                    PhoneHero(
                        item = hero,
                        actions = rememberUpNextActions(hero, api, queue.hide),
                        height = heroHeight,
                        onClick = { hero.source?.let(onContinueClick) },
                        modifier = Modifier.showingBadge(spotlight, hero.spotlight()),
                    )
                }
            }

            if (stack.isNotEmpty()) {
                item(key = "upnext-strip") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            continueTitle(upNext),
                            color = colors.textHi,
                            style = KobappTheme.type.h3,
                        )
                        // One horizontal axis, bounded height: a vertical list grew with the
                        // queue, and a second axis inside a vertically scrolling page makes the
                        // swipe ambiguous. The trailing peek is what advertises the rest.
                        Box {
                            // Continue watching earns the loudest treatment after the hero, so
                            // these are backdrop cards rather than the compact list rows.
                            val stackState = rememberLazyListState()
                            SpotlightOnRowScroll(spotlight, stackState) { stack.getOrNull(it)?.spotlight() }
                            LazyRow(
                                state = stackState,
                                modifier = Modifier.bleedHorizontally(gutter).fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = gutter),
                                horizontalArrangement = Arrangement.spacedBy(UpNextCardGap),
                            ) {
                                itemsIndexed(stack) { i, item ->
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
                                        actions = rememberUpNextActions(item, api, queue.hide),
                                        modifier = Modifier.showingBadge(spotlight, item.spotlight()),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            rows.forEach { row ->
                item(key = row.key) {
                    HomePhoneRow(row, api, spotlight, onContinueClick, onRecentClick, onDiscoverItemClick, onLiveClick, onUpcomingClick, onOpenSection, onSeeAll)
                }
            }
        }
    }
}

@Composable
private fun PhoneHero(item: UpNextItem, actions: List<CardAction>, height: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    val accent = colors.accentForMediaType(item.mediaType)
    var showMenu by remember { mutableStateOf(false) }
    val menuAnchor = remember { FocusRequester() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(KobappTheme.shapes.hero)
            .border(1.dp, colors.lineSoft, KobappTheme.shapes.hero)
            .focusRequester(menuAnchor)
            .pointerHoverIcon(PointerIcon.Hand)
            .tvClickable(rememberTvFocusState(), if (actions.isNotEmpty()) { { showMenu = true } } else null, onClick),
    ) {
        CardMenu(actions, showMenu, menuAnchor, accent) { showMenu = false }
        StripedArt(item.backdropUrl, accent, Modifier.fillMaxSize(), contentDescription = item.title)
        if (continueStreams(item.mediaType, item.mediaId, item.inLibrary)) StreamBadge(Modifier.align(Alignment.TopEnd).padding(10.dp))
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color.Transparent,
                        0.30f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.70f),
                    ),
                ),
            ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Text(
                item.title,
                color = Color.White,
                style = KobappTheme.type.body.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!item.subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    item.subtitle,
                    color = Color.White.copy(alpha = 0.78f),
                    style = KobappTheme.type.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (item.progress != null) {
                Spacer(Modifier.height(10.dp))
                ProgressLine(item.progress, accent)
            }
        }
    }
}

private val PhoneBackdropFade = 240.dp
private const val PhoneBackdropDimTop = 0.2f
private const val PhoneBackdropDimScrolled = 0.5f
