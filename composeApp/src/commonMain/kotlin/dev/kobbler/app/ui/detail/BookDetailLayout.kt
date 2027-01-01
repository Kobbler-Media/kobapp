package dev.kobbler.app.ui.detail

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import coil3.compose.AsyncImage
import dev.kobbler.app.data.Book
import dev.kobbler.app.offline.OfflineKind
import dev.kobbler.app.offline.OfflineState
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.ExpandableText
import dev.kobbler.app.ui.components.KobChip
import dev.kobbler.app.ui.components.KobChipStyle
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.spotlight
import dev.kobbler.app.ui.components.tvAutoGlow
import dev.kobbler.app.ui.kobTopInset
import dev.kobbler.app.ui.offline.OfflineBadge
import dev.kobbler.app.ui.offline.rememberOfflineItem

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookDetailLayout(
    book: Book,
    formFactor: FormFactor,
    accent: Color,
    onBack: () -> Unit,
    actions: @Composable (wide: Boolean, anchor: Modifier) -> Unit,
    modifier: Modifier = Modifier,
    onAuthorClick: (String) -> Unit = {},
    onSeriesClick: (String) -> Unit = {},
    release: String? = null,
    manage: (@Composable () -> Unit)? = null,
    extras: @Composable (gutter: Dp) -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val gutter = gutterFor(formFactor)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val stacked = detailStacked(formFactor, maxWidth)
        val pageScroll = rememberScrollState()
        val top = when {
            stacked -> detailStackedTop
            formFactor == FormFactor.TV -> 56.dp
            else -> kobTopInset + detailWideTop(formFactor)
        }
        var tab by remember(book.id) { mutableStateOf(PageTab.Overview) }
        val words = remember(top) { HeroWords(top) }
        DetailBackdrop(book.spotlight(), pageScroll.asPageScroll(), words, stacked)
        val pageTopHold = rememberPageTopHold(pageScroll.asPageScroll())
        CompositionLocalProvider(LocalBringIntoViewSpec provides pageTopHold.spec) {
            Column(
                Modifier
                    .fillMaxSize()
                    .scrollWhenFocusIsStuck(pageScroll.asPageScroll())
                    .verticalScroll(pageScroll),
            ) {
                Spacer(Modifier.height(top))
                if (stacked) {
                    PhoneBookLayout(
                        book = book,
                        accent = accent,
                        modifier = Modifier.padding(horizontal = gutter).heroWords(words),
                        actions = { actions(false, Modifier) },
                        release = release,
                        onAuthorClick = onAuthorClick,
                        onSeriesClick = onSeriesClick,
                    )
                } else {
                    WideBookHead(
                        book = book,
                        accent = accent,
                        formFactor = formFactor,
                        modifier = Modifier.padding(horizontal = gutter).heroWords(words),
                        actions = { actions(true, pageTopHold.anchor) },
                        release = release,
                        onAuthorClick = onAuthorClick,
                        onSeriesClick = onSeriesClick,
                    )
                }
                if (manage != null) {
                    Spacer(Modifier.height(detailSectionGap(formFactor)))
                    PageTabs(listOf(PageTab.Overview, PageTab.Manage), tab, { tab = it }, Modifier.fillMaxWidth().padding(horizontal = gutter))
                }
                if (manage != null && tab == PageTab.Manage) {
                    Spacer(Modifier.height(DetailTitleGap * 2))
                    Box(Modifier.fillMaxWidth().padding(horizontal = gutter)) { manage() }
                } else {
                    val facts = if (stacked) emptyList() else bookFacts(book)
                    if (facts.isNotEmpty()) {
                        Spacer(Modifier.height(if (manage != null) DetailTitleGap * 2 else detailSectionGap(formFactor) + DetailTitleGap))
                        Box(Modifier.padding(horizontal = gutter)) { FactLines(facts, formFactor) }
                    }
                    extras(gutter)
                }
                Spacer(Modifier.height(64.dp))
            }
        }
        DetailTopBar(pageScroll.asPageScroll(), formFactor, onBack)
        overlay()
    }
}

/** The words and buttons on the left as on a film's page, and the cover where a film has its picture. */
@Composable
private fun WideBookHead(
    book: Book,
    accent: Color,
    formFactor: FormFactor,
    modifier: Modifier,
    actions: @Composable () -> Unit,
    release: String?,
    onAuthorClick: (String) -> Unit,
    onSeriesClick: (String) -> Unit,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(36.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            val measure = Modifier.widthIn(max = heroTextWidth(formFactor))
            BookTitle(book.title, KobappTheme.colors.textHi)
            Spacer(Modifier.height(10.dp))
            AuthorAndSeries(book = book, accent = accent, onAuthorClick = onAuthorClick, onSeriesClick = onSeriesClick, centered = false)
            Spacer(Modifier.height(14.dp))
            Box(measure) {
                TitleFacts(
                    scores = book.rating?.let { { RatingBadge(it, BOOK_RATING_OUT_OF) } },
                    facts = listOf(wordsFact(book.formats.joinToString(", ") { it.uppercase() }), runtimeFact(book.durationSeconds?.let(::formatDuration))),
                    about = listOf(book.genres.take(3).joinToString(", ")),
                    release = release,
                )
            }
            if (!book.description.isNullOrBlank()) {
                Spacer(Modifier.height(16.dp))
                ExpandableText(book.description, measure)
            }
            Spacer(Modifier.height(22.dp))
            actions()
        }
        BookPoster(
            book.coverUrl, accent,
            posterWidth = when (formFactor) {
                FormFactor.Desktop -> 260.dp
                FormFactor.TV -> 180.dp
                FormFactor.Phone -> 150.dp
            },
        )
    }
}

@Composable
private fun bookFacts(book: Book): List<Fact> {
    val ebook = rememberOfflineItem(OfflineKind.Book, book.id)?.state == OfflineState.Complete
    val audio = rememberOfflineItem(OfflineKind.Audiobook, book.id)?.state == OfflineState.Complete
    return listOfNotNull(
        book.narrator?.takeIf { it.isNotBlank() }?.let { "Read by" to it },
        collectSeries(book).takeIf { it.isNotEmpty() }?.let { all -> "Series" to all.joinToString(", ") { (_, name, idx) -> if (idx != null) "$name #${formatIndex(idx)}" else name } },
        (book.formats.map { it.uppercase() } + listOfNotNull("Audiobook".takeIf { book.hasAudiobook })).takeIf { it.isNotEmpty() && book.isInLibrary }?.let { "In your library" to it.joinToString(" · ") },
        listOfNotNull("Book".takeIf { ebook }, "Audiobook".takeIf { audio }).takeIf { it.isNotEmpty() }?.let { "Saved on this device" to it.joinToString(" · ") },
    )
}

@Composable
private fun PhoneBookLayout(
    book: Book,
    accent: Color,
    modifier: Modifier,
    actions: @Composable () -> Unit,
    release: String?,
    onAuthorClick: (String) -> Unit,
    onSeriesClick: (String) -> Unit,
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        BookPoster(book.coverUrl, accent, posterWidth = 200.dp)
        Spacer(Modifier.height(20.dp))
        BookTitle(book.title, KobappTheme.colors.textHi)
        Spacer(Modifier.height(8.dp))
        AuthorAndSeries(book = book, accent = accent, onAuthorClick = onAuthorClick, onSeriesClick = onSeriesClick, centered = true)
        if (book.formats.isNotEmpty() || book.hasAudiobook) {
            Spacer(Modifier.height(14.dp))
            FormatChips(book, accent = accent, centered = true)
        }
        Spacer(Modifier.height(18.dp))
        actions()
        if (release != null) {
            Spacer(Modifier.height(18.dp))
            ReleaseLine(release)
        }
        if (!book.description.isNullOrBlank()) {
            Spacer(Modifier.height(20.dp))
            ExpandableText(book.description)
        }
        if (book.genres.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            GenreChips(book.genres, accent = accent)
        }
    }
}

internal const val BookCoverTag = "book cover"

@Composable
private fun BookPoster(coverUrl: String?, accent: Color, posterWidth: Dp) {
    val colors = KobappTheme.colors
    if (!coverUrl.isNullOrEmpty()) {
        AsyncImage(
            model = coverUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .testTag(BookCoverTag)
                .width(posterWidth)
                .aspectRatio(2f / 3f)
                .clip(KobappTheme.shapes.poster)
                .border(1.dp, colors.lineSoft, KobappTheme.shapes.poster),
        )
    } else {
        Box(
            modifier = Modifier
                .testTag(BookCoverTag)
                .width(posterWidth)
                .aspectRatio(2f / 3f)
                .clip(KobappTheme.shapes.poster)
                .background(colors.elev2)
                .border(1.dp, accent.copy(alpha = 0.4f), KobappTheme.shapes.poster),
        )
    }
}

@Composable
private fun BookTitle(text: String, color: Color) {
    Text(
        text,
        style = KobappTheme.displayTitle,
        color = color,
    )
}

@Composable
private fun AuthorAndSeries(
    book: Book,
    accent: Color,
    onAuthorClick: (String) -> Unit,
    onSeriesClick: (String) -> Unit,
    centered: Boolean,
) {
    val colors = KobappTheme.colors
    val align = if (centered) Alignment.CenterHorizontally else Alignment.Start
    Column(Modifier.rowEndsHere(), horizontalAlignment = align) {
        if (book.authors.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                book.authors.forEachIndexed { i, ref ->
                    if (i > 0) Text(", ", style = KobappTheme.type.bodySm, color = colors.textLo)
                    Text(
                        ref.name,
                        style = KobappTheme.type.body.copy(fontWeight = FontWeight.Medium),
                        color = accent,
                        modifier = Modifier.detailLink(centered) { onAuthorClick(ref.id) },
                    )
                }
            }
        } else if (book.author.isNotBlank()) {
            Text(book.author, style = KobappTheme.type.body, color = colors.textMd)
        }
        val allSeries = collectSeries(book)
        if (allSeries.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            allSeries.forEach { (sId, sName, sIdx) ->
                val label = buildString {
                    append(sName)
                    if (sIdx != null) append(" · ").also { append("Book ${formatIndex(sIdx)}") }
                }
                Text(
                    label.uppercase(),
                    style = KobappTheme.type.bodySm.copy(letterSpacing = 0.12.em),
                    color = colors.textMd,
                    modifier = Modifier.detailLink(centered) { onSeriesClick(sId) },
                )
            }
        }
    }
}

/** Its words start on the page's own edge; the room around them for a press hangs outside it. */
private fun Modifier.detailLink(centered: Boolean, onClick: () -> Unit): Modifier = this
    .offset(x = if (centered) 0.dp else -LinkRoom)
    .tvAutoGlow(cornerRadiusDp = 6f, scale = TvFocusScale.Subtle)
    .clip(RoundedCornerShape(6.dp))
    .pointerHoverIcon(PointerIcon.Hand)
    .clickable(onClick = onClick)
    .padding(horizontal = LinkRoom, vertical = 2.dp)

private val LinkRoom = 4.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormatChips(book: Book, accent: Color, centered: Boolean) {
    val audioAccent = KobappTheme.colors.accAudio
    FlowRow(
        horizontalArrangement = if (centered) Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally) else Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        book.formats.forEach { fmt ->
            val up = fmt.uppercase()
            val isReadable = up in setOf("EPUB", "KEPUB", "MOBI", "AZW3", "FB2", "PDF", "CBZ", "CBR")
            KobChip(
                text = up,
                style = if (isReadable) KobChipStyle.AccentTint else KobChipStyle.Default,
                accent = accent,
            )
        }
        if (book.hasAudiobook) {
            KobChip(text = "AUDIO", style = KobChipStyle.AccentTint, accent = audioAccent)
        }
        val ebook = rememberOfflineItem(OfflineKind.Book, book.id)?.state == OfflineState.Complete
        val audio = rememberOfflineItem(OfflineKind.Audiobook, book.id)?.state == OfflineState.Complete
        if (ebook || audio) {
            OfflineBadge(label = if (ebook && audio && book.hasAudiobook) "Book and audio offline" else "Available offline")
        }
    }
}

private fun collectSeries(book: Book): List<Triple<String, String, Double?>> = buildList {
    if (book.seriesId != null && book.seriesName != null) {
        add(Triple(book.seriesId, book.seriesName, book.seriesIndex))
    }
    book.seriesMemberships
        .filter { it.seriesId != book.seriesId }
        .forEach { add(Triple(it.seriesId, it.seriesName, it.seriesIndex)) }
}

private fun formatIndex(idx: Double): String =
    if (idx == idx.toLong().toDouble()) idx.toLong().toString() else idx.toString()

private fun formatDuration(seconds: Double): String {
    val total = seconds.toLong()
    val h = total / 3600
    val m = (total % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}