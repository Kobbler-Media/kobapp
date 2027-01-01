package dev.kobbler.app.ui.detail

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.TitleScores
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.CastRow
import dev.kobbler.app.ui.components.ExpandableText
import dev.kobbler.app.ui.components.spotlight
import dev.kobbler.app.ui.kobTopInset

/** A film's page or an episode's: [manage] adds a tab beside the overview, and [afterFacts] stands before the cast. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MovieDetailLayout(
    movie: Movie,
    formFactor: FormFactor,
    accent: Color,
    onBack: () -> Unit,
    actions: @Composable (wide: Boolean, anchor: Modifier) -> Unit,
    facts: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    lines: List<Fact> = movieFacts(movie),
    manage: (@Composable () -> Unit)? = null,
    afterFacts: (@Composable () -> Unit)? = null,
    extras: (@Composable (gutter: Dp) -> Unit)? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
    heading: String? = null,
    picture: (@Composable (Modifier) -> Unit)? = null,
) {
    val gutter = gutterFor(formFactor)

    BoxWithConstraints(modifier.fillMaxSize()) {
        val stacked = detailStacked(formFactor, maxWidth)
        val sectionGap = detailSectionGap(formFactor)
        val pageScroll = rememberScrollState()
        val hero = movie.spotlight().hasBackdrop
        val links = LocalTitleLinks.current
        var tab by remember(movie.id) { mutableStateOf(links?.returnTab(movie.id) ?: PageTab.Overview) }
        val leavingLinks = remember(links, movie.id, tab) { links?.leaving(movie.id, tab) }
        val top = when {
            !stacked -> kobTopInset + detailWideTop(formFactor) + if (hero) heroTop(formFactor) else 0.dp
            hero -> maxOf(stackedHeroTop(maxWidth), detailStackedTop)
            else -> detailStackedTop
        }
        val words = remember(top) { HeroWords(top) }
        DetailBackdrop(movie.spotlight(), pageScroll.asPageScroll(), words, stacked)
        val pageTopHold = rememberPageTopHold(pageScroll.asPageScroll())
        CompositionLocalProvider(LocalBringIntoViewSpec provides pageTopHold.spec, LocalTitleLinks provides leavingLinks) {
            Column(Modifier.fillMaxSize().scrollWhenFocusIsStuck(pageScroll.asPageScroll()).verticalScroll(pageScroll)) {
                Spacer(Modifier.height(top))
                if (stacked) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = gutter).heroWords(words)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                            if (!hero) DetailPoster(movie.posterUrl, accent, Modifier.width(120.dp))
                            Column(Modifier.weight(1f)) {
                                DetailTitle(movie.title, movie.logoUrl)
                                if (heading != null) {
                                    Spacer(Modifier.height(6.dp))
                                    Heading(heading)
                                }
                                Spacer(Modifier.height(10.dp))
                                facts()
                            }
                        }
                        if (movie.synopsis != null) {
                            Spacer(Modifier.height(14.dp))
                            ExpandableText(movie.synopsis)
                        }
                        Spacer(Modifier.height(16.dp))
                        actions(false, Modifier)
                        if (picture != null) {
                            Spacer(Modifier.height(18.dp))
                            picture(Modifier.fillMaxWidth())
                        }
                    }
                } else {
                    WideHead(movie, formFactor, accent, heading, facts, picture, this@BoxWithConstraints.maxWidth, gutter, Modifier.heroWords(words)) { actions(true, pageTopHold.anchor) }
                }

                val section = Modifier.fillMaxWidth().padding(horizontal = gutter)
                if (manage != null) {
                    Spacer(Modifier.height(sectionGap))
                    PageTabs(listOf(PageTab.Overview, PageTab.Manage), tab, { tab = it }, section)
                }
                if (manage != null && tab == PageTab.Manage) {
                    Spacer(Modifier.height(DetailTitleGap * 2))
                    Box(section) { manage() }
                } else {
                    if (lines.isNotEmpty()) {
                        Spacer(Modifier.height(if (manage != null) DetailTitleGap * 2 else sectionGap))
                        Box(section) { FactLines(lines, formFactor) }
                    }
                    if (afterFacts != null) {
                        Spacer(Modifier.height(sectionGap))
                        Box(section) { afterFacts() }
                    }
                    if (movie.cast.isNotEmpty()) {
                        Spacer(Modifier.height(sectionGap))
                        CastRow(movie.cast, section, gutter)
                    }
                    if (extras != null) {
                        Spacer(Modifier.height(sectionGap))
                        extras(gutter)
                    }
                }

                Spacer(Modifier.height(64.dp))
            }
        }

        DetailTopBar(pageScroll.asPageScroll(), formFactor, onBack)

        overlay()
    }
}

private val PictureMinWidth = 200.dp
private val PictureMaxWidth = 380.dp

@Composable
private fun WideHead(
    movie: Movie,
    formFactor: FormFactor,
    accent: Color,
    heading: String?,
    facts: @Composable () -> Unit,
    picture: (@Composable (Modifier) -> Unit)?,
    pageWidth: Dp,
    gutter: Dp,
    modifier: Modifier,
    actions: @Composable () -> Unit,
) {
    val hero = movie.spotlight().hasBackdrop
    val textWidth = heroTextWidth(formFactor)
    // Beside the text and above the buttons, which run the full width of the page.
    val pictureWidth = (pageWidth - gutter * 2 - textWidth - 24.dp).coerceAtMost(PictureMaxWidth)
    val pictured = picture != null && hero && pictureWidth >= PictureMinWidth
    val headSize = if (pictured) Modifier.widthIn(max = textWidth).heightIn(min = pictureWidth * 9f / 16f) else Modifier
    Box(modifier) {
        if (pictured) picture(Modifier.align(Alignment.TopEnd).padding(end = gutter).width(pictureWidth))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(36.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (!hero) DetailPoster(movie.posterUrl, accent, Modifier.width(widePosterWidth(formFactor)))
            Column(Modifier.weight(1f)) {
                Column(headSize) {
                    DetailTitle(movie.title, movie.logoUrl)
                    if (heading != null) {
                        Spacer(Modifier.height(12.dp))
                        Heading(heading)
                    }
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.widthIn(max = textWidth)) { facts() }
                    if (movie.synopsis != null) {
                        Spacer(Modifier.height(16.dp))
                        // Capped where the page is not: a synopsis set across a 1600dp
                        // window is one long line the eye loses its place in.
                        ExpandableText(movie.synopsis, Modifier.widthIn(max = if (hero) textWidth else 900.dp))
                    }
                }
                Spacer(Modifier.height(22.dp))
                actions()
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = KobappTheme.type.h2, color = KobappTheme.colors.textHi)
}

@Composable
internal fun MovieFacts(movie: Movie, scores: TitleScores? = null, mine: MyRatingState? = null, release: String? = null) = TitleFacts(
    scores = titleScores(movie.rating, scores, mine),
    facts = listOf(wordsFact(movie.year.takeIf { it != 0 }?.toString()), certificateFact(movie.contentRating), runtimeFact(movie.duration)),
    about = listOf(movie.genres.take(3).joinToString(", ")),
    release = listOfNotNull(release, "Watched".takeIf { movie.isWatched }).joinToString(" · ").ifEmpty { null },
)
