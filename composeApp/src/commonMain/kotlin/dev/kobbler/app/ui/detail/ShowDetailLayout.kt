package dev.kobbler.app.ui.detail

import androidx.compose.foundation.background
import dev.kobbler.app.ui.offline.metaShowOffline

import dev.kobbler.app.ui.components.KobBackButton
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.Text
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.TitleExtras
import dev.kobbler.app.data.TitleScores
import dev.kobbler.app.ui.components.bleedHorizontally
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
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.CastRow
import dev.kobbler.app.ui.components.BackButtonGutter
import dev.kobbler.app.ui.components.BackButtonTop
import dev.kobbler.app.ui.components.ExpandableText
import dev.kobbler.app.ui.components.spotlight
import dev.kobbler.app.ui.detail.tvshow.SeasonFocus
import dev.kobbler.app.ui.detail.tvshow.SeasonTabs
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
    episodeTotal: Int,
    formFactor: FormFactor,
    accent: Color,
    selectedSeasonIdx: Int,
    onSeasonSelected: (Int) -> Unit,
    onBack: () -> Unit,
    actions: @Composable (wide: Boolean, anchor: Modifier, exitDown: FocusRequester?) -> Unit,
    seasonMenu: @Composable (fallbackFocus: FocusRequester?) -> SeasonMenu?,
    episodes: LazyListScope.(seasonFocus: SeasonFocus?) -> Unit,
    topBarStatus: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    api: KobblerApi? = null,
    online: TitleExtras = TitleExtras(),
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
    var picked by remember(show.id) { mutableStateOf(links?.returnTab(show.id) ?: ShowTab.Episodes) }
    val tabbed = show.seasons.isNotEmpty() && (show.cast.isNotEmpty() || showFacts(show).isNotEmpty())
    val tab = picked.takeIf { tabbed }
    val episodesShown = show.seasons.isNotEmpty() && tab != ShowTab.Overview
    val leavingLinks = remember(links, show.id, picked) { links?.leaving(show.id, picked) }
    val body = ShowBody(show, episodeTotal, accent, selectedSeasonIdx, onSeasonSelected, actions, seasonMenu, tab, { picked = it }, online.scores)
    // The head is a lazy item, so its actions register during measure; a back button
    // composed before then would be all entry focus could find.
    var headPlaced by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val stacked = detailStacked(formFactor, maxWidth)
        DetailBackdrop(show.spotlight(), accent, pageScroll, hero = show.spotlight().hasBackdrop, stacked = stacked)

        CompositionLocalProvider(LocalBringIntoViewSpec provides pageTopHold.spec, LocalTitleLinks provides leavingLinks) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .scrollWhenFocusIsStuck(pageScroll, asFocusTarget = false)
                    .focusReveal { key -> listState.revealEpisode(key, season) },
                state = listState,
                contentPadding = PaddingValues(
                    start = gutter,
                    end = gutter,
                    top = if (stacked) detailStackedTop else kobTopInset + if (formFactor == FormFactor.TV) 56.dp else detailWideTop(formFactor),
                    bottom = 64.dp,
                ),
            ) {
                item(key = HeadKey, contentType = HeadKey) {
                    Box(Modifier.onPlaced { headPlaced = true }) {
                        if (stacked) PhoneHead(body, pageTopHold.anchor) else WideHead(body, formFactor, pageTopHold.anchor, seasonFocus)
                    }
                }
                if (episodesShown) {
                    episodes(seasonFocus.takeIf { !stacked })
                } else {
                    val facts = showFacts(show)
                    if (facts.isNotEmpty()) {
                        item(key = FactsKey, contentType = FactsKey) {
                            Column(Modifier.padding(top = sectionGap)) { FactLines(facts, formFactor) }
                        }
                    }
                    if (show.cast.isNotEmpty()) {
                        item(key = CastKey, contentType = CastKey) {
                            CastRow(show.cast, Modifier.padding(top = sectionGap), gutter)
                        }
                    }
                }
                if (api != null && online.rows.isNotEmpty()) {
                    item(key = RailsKey, contentType = RailsKey) {
                        ExtraRails(online, api, gutter, Modifier.bleedHorizontally(gutter).padding(top = sectionGap))
                    }
                }
            }
        }

        TopBar(
            scroll = pageScroll,
            show = show,
            formFactor = formFactor,
            gutter = gutter,
            accent = accent,
            status = topBarStatus,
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

private const val HeadKey = "head"
private const val CastKey = "cast"
private const val FactsKey = "facts"
private const val RailsKey = "rails"

/**
 * Scrolls a remembered episode row into composition so a restore can land on it. Assumes
 * the `episodes` slot lists [season]'s episodes in order, straight after the head item.
 */
private suspend fun LazyListState.revealEpisode(key: String, season: Season?): Boolean {
    if (season == null) return false
    val number = key.removePrefix("season.${season.number}.episode.").takeIf { it != key }
        ?.substringBefore('.')?.toIntOrNull() ?: return false
    val idx = season.episodes.indexOfFirst { it.number == number }
    if (idx < 0) return false
    scrollToItem(idx + 1)
    return true
}

private class ShowBody(
    val show: TvShow,
    val episodeTotal: Int,
    val accent: Color,
    val selectedSeasonIdx: Int,
    val onSeasonSelected: (Int) -> Unit,
    val actions: @Composable (wide: Boolean, anchor: Modifier, exitDown: FocusRequester?) -> Unit,
    val seasonMenu: @Composable (fallbackFocus: FocusRequester?) -> SeasonMenu?,
    val tab: ShowTab?,
    val onTab: (ShowTab) -> Unit,
    val scores: TitleScores?,
)

@Composable
private fun WideHead(body: ShowBody, formFactor: FormFactor, actionsAnchor: Modifier, seasonFocus: SeasonFocus) {
    val show = body.show
    val colors = KobappTheme.colors
    val posterWidth = when (formFactor) {
        FormFactor.TV -> 200.dp
        FormFactor.Phone -> 160.dp
        FormFactor.Desktop -> 280.dp
    }

    val hero = show.spotlight().hasBackdrop
    Column(Modifier.fillMaxWidth()) {
        if (hero) Spacer(Modifier.height(heroTop(formFactor)))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(36.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (!hero) DetailPoster(show.posterUrl, body.accent, Modifier.width(posterWidth))

            Column(modifier = Modifier.weight(1f)) {
                DetailTitle(show.title, show.logoUrl)
                Spacer(Modifier.height(14.dp))
                MetaRow(show, body.episodeTotal, body.scores)
                if (show.synopsis != null) {
                    Spacer(Modifier.height(16.dp))
                    // Capped where the episode list is not: a synopsis set across a
                    // 1600dp window is one long line the eye loses its place in.
                    ExpandableText(show.synopsis, Modifier.widthIn(max = if (hero) heroTextWidth(formFactor) else 900.dp))
                }
                Spacer(Modifier.height(24.dp))
                body.actions(true, actionsAnchor, seasonFocus.tabs.takeIf { show.seasons.isNotEmpty() && body.tab != ShowTab.Overview })
            }
        }

        // Full width, below the hero rather than beside it: as a column next to the
        // actions the episode rows kept their narrow measure all the way down the page,
        // clipping every synopsis against a screen of empty gutter.
        if (body.tab != null) {
            Spacer(Modifier.height(detailSectionGap(formFactor)))
            PageTabs(body.tab, body.onTab, formFactor, remember { FocusRequester() })
        }
        if (show.seasons.isNotEmpty() && body.tab != ShowTab.Overview) {
            Spacer(Modifier.height(if (body.tab == null) detailSectionGap(formFactor) else DetailTitleGap))
            SeasonTabs(
                show.seasons, body.selectedSeasonIdx, body.accent, formFactor, body.onSeasonSelected,
                entryFocus = seasonFocus.tabs,
                exitDown = seasonFocus.episodes,
                menu = body.seasonMenu(seasonFocus.tabs),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun PhoneHead(body: ShowBody, actionsAnchor: Modifier) {
    val show = body.show
    val hero = show.spotlight().hasBackdrop
    Column(Modifier.fillMaxWidth()) {
        if (hero) Spacer(Modifier.height(heroTop(FormFactor.Phone, stacked = true)))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
            if (!hero) DetailPoster(show.posterUrl, body.accent, Modifier.width(120.dp))
            Column(modifier = Modifier.weight(1f)) {
                DetailTitle(show.title, show.logoUrl)
                Spacer(Modifier.height(8.dp))
                MetaRow(show, body.episodeTotal, body.scores)
            }
        }
        if (show.synopsis != null) {
            Spacer(Modifier.height(14.dp))
            ExpandableText(show.synopsis, collapsedMaxLines = 3)
        }
        Spacer(Modifier.height(16.dp))
        body.actions(false, actionsAnchor, null)
        if (body.tab != null) {
            Spacer(Modifier.height(detailSectionGap(FormFactor.Phone)))
            PageTabs(body.tab, body.onTab, FormFactor.Phone, remember { FocusRequester() })
        }
        if (show.seasons.isNotEmpty() && body.tab != ShowTab.Overview) {
            Spacer(Modifier.height(if (body.tab == null) detailSectionGap(FormFactor.Phone) else DetailTitleGap))
            SeasonTabs(
                show.seasons, body.selectedSeasonIdx, body.accent, FormFactor.Phone, body.onSeasonSelected,
                menu = body.seasonMenu(null),
            )
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun MetaRow(show: TvShow, episodeTotal: Int, scores: TitleScores?) {
    val facts = KobappTheme.colors.textHi.takeIf { show.spotlight().hasBackdrop }
    DetailMeta(
        metaBadge(metaShowOffline(show)),
        *scoreFacts(show.rating, scores),
        metaText(show.year.takeIf { it != 0 }?.toString(), facts),
        metaCertificate(show.contentRating, facts),
        metaRuntime(show.episodeLength, facts),
        metaText(show.network, facts),
        metaText(show.genres.take(3).joinToString(", ").ifEmpty { null }, facts),
        metaText(show.seasons.size.takeIf { it > 0 }?.let { n -> "$n season${if (n != 1) "s" else ""} · $episodeTotal ep" }, facts),
        metaText(show.nextAiring?.let { "Next: $it" }, facts),
    )
}

@Composable
private fun TopBar(
    show: TvShow,
    scroll: PageScroll,
    formFactor: FormFactor,
    gutter: Dp,
    accent: Color,
    status: @Composable () -> Unit,
    showBack: Boolean,
    onBack: () -> Unit,
    onBackFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KobappTheme.colors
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
                accent = accent,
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

        if (formFactor != FormFactor.Phone) {
            Spacer(Modifier.weight(1f))
            status()
        }
    }
}

@Composable
internal fun TopBarStatus(text: String, color: Color = KobappTheme.colors.textHi) {
    Text(
        text.uppercase(),
        style = KobappTheme.type.bodySm.copy(letterSpacing = 0.12.em),
        color = color,
        modifier = Modifier
            .background(KobappTheme.colors.bg.copy(alpha = 0.78f), KobappTheme.shapes.pill)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    )
}
