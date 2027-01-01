package dev.kobbler.app.ui.dashboard.home

import dev.kobbler.app.data.TitleFilter

import dev.kobbler.app.ui.components.SpotlightLayer
import dev.kobbler.app.ui.dashboard.scrolledDim
import dev.kobbler.app.ui.scrollsUnderTopChrome
import dev.kobbler.app.ui.LocalTopChromeOverlap
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.HomeData
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.RecentlyAddedItem
import dev.kobbler.app.data.defaultMenu
import dev.kobbler.app.data.UpcomingItem
import dev.kobbler.app.data.ContinueItem
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.Section
import dev.kobbler.app.ui.components.SpotlightOnScroll
import dev.kobbler.app.ui.components.hostedBackdrop
import dev.kobbler.app.ui.components.showingBadge
import dev.kobbler.app.ui.components.bottomItemKey
import dev.kobbler.app.ui.components.rememberSpotlightState
import dev.kobbler.app.ui.components.spotlight
import dev.kobbler.app.ui.navigation.UpNextCardGap

@Composable
internal fun HomePhone(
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
) {
    val gutter = KobappTheme.dimens.pageGutterPhone
    val lead = rememberHomeLead(homeData, menu)
    val queue = lead.lead
    val upcoming = rememberUpcomingQueue(homeData.upcoming)
    val rows = remember(homeData, lead, upcoming, live, menu) { homeRows(homeData, lead, upcoming, live, menu) }
    val upNext = queue.items
    val hero = upNext.firstOrNull()
    val opens = HomeOpens(onContinueClick, onContinueDetails, onRecentClick, onDiscoverItemClick, onLiveClick, onUpcomingClick)

    val listState = rememberLazyListState()
    val spotlight = rememberSpotlightState(hero?.spotlight() ?: rows.firstOrNull()?.spotlights?.firstOrNull())
    SpotlightOnScroll(
        state = spotlight,
        position = { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset },
        atTop = { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 },
        bottomRow = {
            when (val key = listState.bottomItemKey()) {
                "hero" -> listOfNotNull(spotlight.subject)
                "upnext-strip" -> upNext.map { it.spotlight() }
                else -> rows.firstOrNull { it.key == key }?.spotlights.orEmpty()
            }
        },
    )
    val hasSpotlight by remember(spotlight) { derivedStateOf { spotlight.shown != null } }
    val dim = scrolledDim(remember(listState) { { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset } })
    val hosted = hostedBackdrop(spotlight, dim)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (hasSpotlight && !hosted) SpotlightLayer({ spotlight.shown }, dim, Modifier.fillMaxSize())
        val heroHeight = phoneHeroHeight(maxHeight)
        LazyColumn(
            state = listState,
            modifier = Modifier.scrollsUnderTopChrome(listState).fillMaxSize(),
            contentPadding = PaddingValues(start = gutter, end = gutter, top = LocalTopChromeOverlap.current, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(KobappTheme.dimens.sectionGap),
        ) {
            if (hero != null || rows.any { row -> row.spotlights.any { it.title != null } }) {
                item(key = "hero") {
                    Box(Modifier.fillMaxWidth().height(heroHeight), contentAlignment = Alignment.BottomCenter) {
                        homeHero(spotlight.subject, upNext, null, rows, opens)?.let { HomeBillboard(it, heroHeight, onFocused = {}) }
                    }
                }
            }

            if (upNext.isNotEmpty()) {
                item(key = "upnext-strip") {
                    PhoneRail(
                        continueTitle(upNext), upNext, spotlight, { it.spotlight() }, UpNextCardGap,
                        end = if (lead.watching) { { SectionCard(Section.Watchlist, onOpenSection) } } else null,
                    ) { item ->
                        UpNextCard(
                            item, api, queue.hide,
                            onClick = { item.source?.let(onContinueClick) },
                            modifier = Modifier.showingBadge(spotlight, item.spotlight()),
                        )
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

/** About two fifths of the screen, and less when it is turned sideways. */
internal fun phoneHeroHeight(screen: Dp): Dp = minOf((screen * 0.4f).coerceIn(220.dp, 320.dp), screen * 0.55f)
