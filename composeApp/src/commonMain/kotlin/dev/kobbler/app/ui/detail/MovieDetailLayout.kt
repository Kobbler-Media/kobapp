package dev.kobbler.app.ui.detail

import dev.kobbler.app.offline.OfflineKind
import dev.kobbler.app.ui.offline.metaOffline
import dev.kobbler.app.ui.offline.rememberOfflineItem

import dev.kobbler.app.ui.components.KobBackButton
import androidx.compose.foundation.ScrollState
import dev.kobbler.app.ui.components.spotlight
import dev.kobbler.app.ui.components.BackButtonGutter
import dev.kobbler.app.ui.components.BackButtonTop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.kobbler.app.data.Movie
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.CastRow
import dev.kobbler.app.ui.components.ExpandableText
import dev.kobbler.app.ui.kobTopInset
import dev.kobbler.app.ui.safeTopPadding

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MovieDetailLayout(
    movie: Movie,
    formFactor: FormFactor,
    accent: Color,
    onBack: () -> Unit,
    onPersonClick: ((String) -> Unit)?,
    actions: @Composable (wide: Boolean, anchor: Modifier) -> Unit,
    modifier: Modifier = Modifier,
    topBarStatus: @Composable () -> Unit = {},
    aside: (@Composable () -> Unit)? = null,
    extras: (@Composable (gutter: Dp) -> Unit)? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
    heading: String? = null,
    crumb: String = movieCrumb(movie),
    meta: @Composable () -> Unit = { MovieMeta(movie) },
    picture: (@Composable (Modifier) -> Unit)? = null,
) {
    val colors = KobappTheme.colors
    val gutter = gutterFor(formFactor)
    val isPhone = formFactor == FormFactor.Phone

    BoxWithConstraints(modifier.fillMaxSize()) {
        val stacked = detailStacked(formFactor, maxWidth)
        val asideInline = maxWidth < detailThirdColumnMinWidth
        val pageScroll = rememberScrollState()
        val hero = movie.spotlight().hasBackdrop
        DetailBackdrop(movie.spotlight(), accent, pageScroll.asPageScroll(), hero = hero, stacked = stacked)
        val pageTopHold = rememberPageTopHold(pageScroll.asPageScroll())
        CompositionLocalProvider(LocalBringIntoViewSpec provides pageTopHold.spec) {
        Column(Modifier.fillMaxSize().scrollWhenFocusIsStuck(pageScroll.asPageScroll()).verticalScroll(pageScroll)) {
            if (stacked) {
                Spacer(Modifier.height(detailStackedTop + if (hero) heroTop(FormFactor.Phone) else 0.dp))
                Column(Modifier.fillMaxWidth().padding(horizontal = gutter)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                        if (!hero) DetailPoster(movie.posterUrl, accent, Modifier.width(120.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            DetailTitle(movie.title, movie.year, movie.logoUrl)
                            if (heading != null) {
                                Spacer(Modifier.height(6.dp))
                                Heading(heading)
                            }
                            if (movie.tagline != null) {
                                Spacer(Modifier.height(6.dp))
                                Tagline(movie.tagline)
                            }
                            Spacer(Modifier.height(10.dp))
                            meta()
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    actions(false, Modifier)
                    if (picture != null) {
                        Spacer(Modifier.height(18.dp))
                        picture(Modifier.fillMaxWidth())
                    }
                    if (aside != null) {
                        Spacer(Modifier.height(18.dp))
                        aside()
                    }
                    if (movie.synopsis != null) {
                        Spacer(Modifier.height(18.dp))
                        ExpandableText(movie.synopsis)
                    }
                    Spacer(Modifier.height(16.dp))
                    FactLines(movieFacts(movie, released = aside == null), formFactor)
                }
            } else {
                Spacer(Modifier.height(kobTopInset + detailWideTop(formFactor) + if (hero && !isPhone) heroTop(formFactor) else 0.dp))
                val textWidth = heroTextWidth(formFactor)
                // Beside the text and above the buttons, which run the full width of the page.
                val pictureWidth = (this@BoxWithConstraints.maxWidth - gutter * 2 - textWidth - 24.dp).coerceAtMost(PictureMaxWidth)
                val pictured = picture != null && hero && pictureWidth >= PictureMinWidth
                val headSize = if (pictured) Modifier.widthIn(max = textWidth).heightIn(min = pictureWidth * 9f / 16f) else Modifier
                Box {
                    if (pictured) picture(Modifier.align(Alignment.TopEnd).padding(end = gutter).width(pictureWidth))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = gutter),
                        horizontalArrangement = Arrangement.spacedBy(36.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        if (!hero) DetailPoster(
                            movie.posterUrl,
                            accent,
                            Modifier.width(
                                when (formFactor) {
                                    FormFactor.TV -> 200.dp
                                    FormFactor.Phone -> 160.dp
                                    FormFactor.Desktop -> 280.dp
                                },
                            ),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Column(headSize) {
                                DetailTitle(movie.title, movie.year, movie.logoUrl)
                                if (heading != null) {
                                    Spacer(Modifier.height(12.dp))
                                    Heading(heading)
                                }
                                if (movie.tagline != null) {
                                    Spacer(Modifier.height(10.dp))
                                    Tagline(movie.tagline)
                                }
                                Spacer(Modifier.height(16.dp))
                                meta()
                                if (movie.synopsis != null) {
                                    Spacer(Modifier.height(26.dp))
                                    // Capped where the page is not: a synopsis set across a 1600dp
                                    // window is one long line the eye loses its place in.
                                    Text(
                                        movie.synopsis,
                                        style = KobappTheme.type.body,
                                        color = colors.textMd,
                                        modifier = Modifier.widthIn(max = if (hero) textWidth else 900.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(30.dp))
                            actions(true, pageTopHold.anchor)
                            if (aside != null && asideInline) {
                                Spacer(Modifier.height(24.dp))
                                Column(Modifier.widthIn(max = 420.dp)) { aside() }
                            }
                            Spacer(Modifier.height(24.dp))
                            FactLines(movieFacts(movie, released = aside == null), formFactor)
                        }
                        if (aside != null && !asideInline) {
                            Column(
                                modifier = Modifier.widthIn(min = 260.dp, max = 360.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) { aside() }
                        }
                    }
                }
            }

            if (movie.cast.isNotEmpty()) {
                Spacer(Modifier.height(if (isPhone) 24.dp else 48.dp))
                CastSection(
                    movie = movie,
                    accent = accent,
                    gutter = gutter,
                    onPersonClick = onPersonClick,
                )
            }

            if (extras != null) {
                Spacer(Modifier.height(if (isPhone) 24.dp else 48.dp))
                extras(gutter)
            }

            Spacer(Modifier.height(64.dp))
        }
        }

        TopBar(
            scroll = pageScroll,
            crumb = crumb,
            formFactor = formFactor,
            gutter = gutter,
            accent = accent,
            status = topBarStatus,
            onBack = onBack,
        )

        overlay()
    }
}

private val PictureMinWidth = 200.dp
private val PictureMaxWidth = 380.dp

private fun movieCrumb(movie: Movie): String =
    listOfNotNull("Movies", movie.genres.firstOrNull(), movie.year.takeIf { it != 0 }?.toString()).joinToString(" · ")

@Composable
private fun Heading(text: String) {
    Text(text, style = KobappTheme.type.h2, color = KobappTheme.colors.textHi)
}

@Composable
private fun Tagline(text: String) {
    Text(
        text,
        style = KobappTheme.type.caption.copy(fontStyle = FontStyle.Italic),
        color = KobappTheme.colors.textMd,
    )
}

@Composable
private fun MovieMeta(movie: Movie) {
    val facts = KobappTheme.colors.textHi.takeIf { movie.spotlight().hasBackdrop }
    DetailMeta(
        metaOffline(rememberOfflineItem(OfflineKind.Movie, movie.id)),
        logoYear(movie.year, movie.logoUrl, facts),
        metaText(movie.duration, facts),
        metaText(movie.contentRating, facts),
        metaRating(movie.rating),
        metaText(movie.genres.take(3).joinToString(", ").ifEmpty { null }, facts),
    )
}

@Composable
private fun CastSection(
    movie: Movie,
    accent: Color,
    gutter: Dp,
    onPersonClick: ((String) -> Unit)?,
) {
    CastRow(
        cast = movie.cast,
        onPersonClick = onPersonClick,
        accent = accent,
        modifier = Modifier.fillMaxWidth().padding(horizontal = gutter),
    )
}

@Composable
private fun TopBar(
    crumb: String,
    scroll: ScrollState,
    formFactor: FormFactor,
    gutter: Dp,
    accent: Color,
    status: @Composable () -> Unit,
    onBack: () -> Unit,
) {
    val colors = KobappTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .detailTopScrim(scroll.asPageScroll())
            .safeTopPadding()
            .padding(start = BackButtonGutter(formFactor, gutter), end = gutter, top = BackButtonTop, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Not on TV: nothing in the D-pad graph reaches this pinned bar, and the
        // remote's BACK already unwinds the detail destination.
        if (formFactor != FormFactor.TV) {
            KobBackButton(onBack, accent = accent)
        }

        if (formFactor != FormFactor.Phone) {
            Text(
                crumb.uppercase(),
                style = KobappTheme.type.bodySm.copy(letterSpacing = 0.12.em),
                color = colors.textLo,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            status()
        }
    }
}

