package dev.kobbler.app.ui.detail

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.TitleExtras
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.components.BackButtonGutter
import dev.kobbler.app.ui.components.BackButtonTop
import dev.kobbler.app.ui.components.CastRow
import dev.kobbler.app.ui.components.ExpandableText
import dev.kobbler.app.ui.components.KobBackButton
import dev.kobbler.app.ui.components.bleedHorizontally
import dev.kobbler.app.ui.components.spotlight
import dev.kobbler.app.ui.detail.tvshow.SeasonFocus
import dev.kobbler.app.ui.detail.tvshow.SeasonTabs
import dev.kobbler.app.ui.detail.tvshow.episodeColumns
import dev.kobbler.app.ui.kobTopInset
import dev.kobbler.app.ui.safeTopPadding
import dev.kobbler.kobfocus.LocalFocusScope
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusReveal
import kotlinx.coroutines.launch

internal typealias SeasonMenu = @Composable ColumnScope.(close: () -> Unit) -> Unit

/**
 * A show's page, whether the library holds it or Discover is previewing it: everything
 * but what its actions do and where its episodes come from.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShowDetailLayout(
    show: TvShow,
    formFactor: FormFactor,
    accent: Color,
    selectedSeasonIdx: Int,
    onSeasonSelected: (Int) -> Unit,
    onBack: () -> Unit,
    actions: @Composable (wide: Boolean, anchor: Modifier, exitDown: FocusRequester?) -> Unit,
    seasonMenu: @Composable (fallbackFocus: FocusRequester?) -> SeasonMenu?,
    episodes: LazyListScope.(seasonFocus: SeasonFocus?, columns: Int) -> Unit,
    modifier: Modifier = Modifier,
    api: KobblerApi? = null,
    online: TitleExtras = TitleExtras(),
    mine: MyRatingState? = null,
    watched: Boolean = false,
    manage: (@Composable () -> Unit)? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val gutter = gutterFor(formFactor)
    val sectionGap = detailSectionGap(formFactor)
    val listState = rememberLazyListState()
    val pageScroll = listState.asPageScroll()
    val pageTopHold = rememberPageTopHold(pageScroll)
    val pageScope = rememberCoroutineScope()
    val seasonFocus = remember { SeasonFocus() }
    val season = show.seasons.getOrNull(selectedSeasonIdx)
    val links = LocalTitleLinks.current
    var picked by remember(show.id) { mutableStateOf(links?.returnTab(show.id) ?: PageTab.Episodes) }
    val tabs = listOfNotNull(
        PageTab.Episodes.takeIf { show.seasons.isNotEmpty() },
        PageTab.Overview.takeIf { show.cast.isNotEmpty() || showFacts(show).isNotEmpty() },
        PageTab.Manage.takeIf { manage != null },
    )
    val tab = picked.takeIf { it in tabs } ?: tabs.firstOrNull()
    val leavingLinks = remember(links, show.id, picked) { links?.leaving(show.id, picked) }
    val body = ShowBody(show, accent, selectedSeasonIdx, onSeasonSelected, actions, seasonMenu, tabs, tab, { picked = it }, titleScores(show.rating, online.scores, mine), watched)
    // The head is a lazy item, so its actions register during measure; a back button
    // composed before then would be all entry focus could find.
    var headPlaced by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val stacked = detailStacked(formFactor, maxWidth)
        val hero = show.spotlight().hasBackdrop
        val columns = episodeColumns(formFactor, maxWidth)
        val top = when {
            !stacked -> kobTopInset + (if (formFactor == FormFactor.TV) 56.dp else detailWideTop(formFactor)) + if (hero) heroTop(formFactor) else 0.dp
            hero -> maxOf(stackedHeroTop(maxWidth), detailStackedTop)
            else -> detailStackedTop
        }
        val words = remember(top) { HeroWords(top) }
        DetailBackdrop(show.spotlight(), pageScroll, words, stacked)

        CompositionLocalProvider(LocalBringIntoViewSpec provides pageTopHold.spec, LocalTitleLinks provides leavingLinks) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .scrollWhenFocusIsStuck(pageScroll, asFocusTarget = false)
                    .focusReveal { key -> listState.revealEpisode(key, season, columns) },
                state = listState,
                contentPadding = PaddingValues(
                    start = gutter,
                    end = gutter,
                    top = top,
                    bottom = 64.dp,
                ),
            ) {
                item(key = HeadKey, contentType = HeadKey) {
                    Box(Modifier.onPlaced { headPlaced = true }) {
                        if (stacked) PhoneHead(body, Modifier.heroWords(words), pageTopHold.anchor) else WideHead(body, formFactor, Modifier.heroWords(words), pageTopHold.anchor, seasonFocus)
                    }
                }
                when (tab) {
                    PageTab.Episodes -> episodes(seasonFocus.takeIf { !stacked }, columns)
                    PageTab.Overview -> {
                        val facts = showFacts(show)
                        if (facts.isNotEmpty()) {
                            item(key = FactsKey, contentType = FactsKey) {
                                Column(Modifier.padding(top = DetailTitleGap * 2)) { FactLines(facts, formFactor) }
                            }
                        }
                        if (show.cast.isNotEmpty()) {
                            item(key = CastKey, contentType = CastKey) {
                                CastRow(show.cast, Modifier.padding(top = sectionGap), gutter)
                            }
                        }
                    }
                    PageTab.Manage -> item(key = ManageKey, contentType = ManageKey) {
                        Box(Modifier.padding(top = DetailTitleGap * 2)) { manage?.invoke() }
                    }
                    null -> Unit
                }
                if (api != null && online.rows.isNotEmpty() && tab != PageTab.Manage) {
                    item(key = RailsKey, contentType = RailsKey) {
                        ExtraRails(online, api, gutter, Modifier.bleedHorizontally(gutter).padding(top = sectionGap))
                    }
                }
            }
        }

        TopBar(
            scroll = pageScroll,
            formFactor = formFactor,
            gutter = gutter,
            // Not on TV: nothing in the D-pad graph reaches this pinned bar, and the
            // remote's BACK already unwinds the detail destination.
            showBack = formFactor != FormFactor.TV && headPlaced,
            modifier = Modifier.pageTopOverlay(pageTopHold),
            onBack = onBack,
            // The bar is pinned over the scrolling body, so focusing it while the page
            // is scrolled would otherwise leave the title stranded off-screen.
            onBackFocused = { pageScope.launch { pageScroll.scrollToTop() } },
        )

        overlay()
    }
}

private val SeasonsAbove = 26.dp
/** The first episode's own inset comes on top. */
private val SeasonsBelow = 14.dp
private const val HeadKey = "head"
private const val CastKey = "cast"
private const val FactsKey = "facts"
private const val RailsKey = "rails"
private const val ManageKey = "manage"

/**
 * Scrolls a remembered episode row into composition so a restore can land on it. Assumes
 * the `episodes` slot lists [season]'s episodes in order, [columns] to an item, straight after the head item.
 */
private suspend fun LazyListState.revealEpisode(key: String, season: Season?, columns: Int): Boolean {
    if (season == null) return false
    val number = key.removePrefix("season.${season.number}.episode.").takeIf { it != key }
        ?.substringBefore('.')?.toIntOrNull() ?: return false
    val idx = season.episodes.indexOfFirst { it.number == number }
    if (idx < 0) return false
    scrollToItem(idx / columns + 1)
    return true
}

private class ShowBody(
    val show: TvShow,
    val accent: Color,
    val selectedSeasonIdx: Int,
    val onSeasonSelected: (Int) -> Unit,
    val actions: @Composable (wide: Boolean, anchor: Modifier, exitDown: FocusRequester?) -> Unit,
    val seasonMenu: @Composable (fallbackFocus: FocusRequester?) -> SeasonMenu?,
    val tabs: List<PageTab>,
    val tab: PageTab?,
    val onTab: (PageTab) -> Unit,
    val scores: TitleFact?,
    val watched: Boolean,
) {
    val seasonsShown get() = tab == PageTab.Episodes
}

@Composable
private fun WideHead(body: ShowBody, formFactor: FormFactor, words: Modifier, actionsAnchor: Modifier, seasonFocus: SeasonFocus) {
    val show = body.show
    val hero = show.spotlight().hasBackdrop
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = words.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(36.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (!hero) DetailPoster(show.posterUrl, body.accent, Modifier.width(widePosterWidth(formFactor)))

            Column(modifier = Modifier.weight(1f)) {
                DetailTitle(show.title, show.logoUrl)
                Spacer(Modifier.height(14.dp))
                Box(Modifier.widthIn(max = heroTextWidth(formFactor))) { ShowFacts(show, body.scores, body.watched) }
                if (show.synopsis != null) {
                    Spacer(Modifier.height(16.dp))
                    // Capped where the episode list is not: a synopsis set across a
                    // 1600dp window is one long line the eye loses its place in.
                    ExpandableText(show.synopsis, Modifier.widthIn(max = if (hero) heroTextWidth(formFactor) else 900.dp))
                }
                Spacer(Modifier.height(22.dp))
                body.actions(true, actionsAnchor, seasonFocus.tabs.takeIf { body.seasonsShown })
            }
        }

        // Full width, below the hero rather than beside it: as a column next to the
        // actions the episode rows kept their narrow measure all the way down the page,
        // clipping every synopsis against a screen of empty gutter.
        val tabbed = body.tab != null && body.tabs.size > 1
        if (body.tab != null && tabbed) {
            Spacer(Modifier.height(detailSectionGap(formFactor)))
            PageTabs(body.tabs, body.tab, body.onTab)
        }
        if (body.seasonsShown) {
            Spacer(Modifier.height(SeasonsAbove))
            SeasonTabs(
                show.seasons, body.selectedSeasonIdx, formFactor, body.onSeasonSelected,
                entryFocus = seasonFocus.tabs,
                exitDown = seasonFocus.episodes,
                menu = body.seasonMenu(seasonFocus.tabs),
            )
            Spacer(Modifier.height(SeasonsBelow))
        }
    }
}

@Composable
private fun PhoneHead(body: ShowBody, words: Modifier, actionsAnchor: Modifier) = Column(Modifier.fillMaxWidth()) {
    val show = body.show
    val hero = show.spotlight().hasBackdrop
    Column(words) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
            if (!hero) DetailPoster(show.posterUrl, body.accent, Modifier.width(120.dp))
            Column(modifier = Modifier.weight(1f)) {
                DetailTitle(show.title, show.logoUrl)
                Spacer(Modifier.height(10.dp))
                ShowFacts(show, body.scores, body.watched)
            }
        }
        if (show.synopsis != null) {
            Spacer(Modifier.height(14.dp))
            ExpandableText(show.synopsis)
        }
        Spacer(Modifier.height(16.dp))
        body.actions(false, actionsAnchor, null)
    }
    if (body.tab != null && body.tabs.size > 1) {
        Spacer(Modifier.height(detailSectionGap(FormFactor.Phone)))
        PageTabs(body.tabs, body.tab, body.onTab)
    }
    if (body.seasonsShown) {
        Spacer(Modifier.height(SeasonsAbove))
        SeasonTabs(
            show.seasons, body.selectedSeasonIdx, FormFactor.Phone, body.onSeasonSelected,
            menu = body.seasonMenu(null),
        )
        Spacer(Modifier.height(SeasonsBelow))
    }
}

@Composable
private fun ShowFacts(show: TvShow, scores: TitleFact?, watched: Boolean) = TitleFacts(
    scores = scores,
    facts = listOf(wordsFact(show.year.takeIf { it != 0 }?.toString()), certificateFact(show.contentRating), runtimeFact(show.episodeLength)),
    about = listOf(show.network, show.genres.take(3).joinToString(", ")),
    release = "Watched".takeIf { watched },
)

@Composable
private fun TopBar(
    scroll: PageScroll,
    formFactor: FormFactor,
    gutter: Dp,
    showBack: Boolean,
    onBack: () -> Unit,
    onBackFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .detailTopScrim(scroll)
            .safeTopPadding()
            .padding(start = BackButtonGutter(formFactor, gutter), end = gutter, top = BackButtonTop, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (showBack) {
            val contentScope = LocalFocusScope.current
            val barScope = rememberCoroutineScope()
            KobBackButton(
                onBack = onBack,
                modifier = Modifier
                    .focusKey("action.back")
                    .onFocusChanged { if (it.isFocused) onBackFocused() }
                    // The body is fillMaxSize and so overlaps this pinned bar rather
                    // than sitting below it, which makes a Down focus search find no
                    // candidate at all. Hand focus back to the content explicitly.
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                            barScope.launch { contentScope.focusFirst() }
                            true
                        } else {
                            false
                        }
                    },
            )
        }
    }
}
