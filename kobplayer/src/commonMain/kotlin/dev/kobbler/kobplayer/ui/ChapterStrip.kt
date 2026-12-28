package dev.kobbler.kobplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val CardGap = 10.dp
private val EdgeRoom = 4.dp

/** Null before the first chapter: a file may mark only its credits. */
internal fun chapterAt(chapters: List<OverlayChapter>, ms: Long): Int? =
    chapters.indexOfLast { it.startMs <= ms }.takeIf { it >= 0 }

internal fun chapterStretch(chapters: List<OverlayChapter>, index: Int, durationMs: Long): ClosedFloatingPointRange<Float>? {
    if (durationMs <= 0) return null
    val chapter = chapters.getOrNull(index) ?: return null
    val end = chapters.getOrNull(index + 1)?.startMs ?: durationMs
    return (chapter.startMs.toFloat() / durationMs).coerceIn(0f, 1f)..(end.toFloat() / durationMs).coerceIn(0f, 1f)
}

/**
 * Chapters as picture cards above the bar. [lit] is the card raised with its stretch of the bar;
 * the strip opens with the playing one under [anchorX], where the button that opened it is.
 */
@Composable
internal fun ChapterStrip(
    chapters: List<OverlayChapter>,
    playing: Int?,
    lit: Int?,
    onLit: (Int) -> Unit,
    onSelect: (OverlayChapter) -> Unit,
    thumbnail: (@Composable (startMs: Long) -> Unit)?,
    chrome: PlayerChrome,
    colors: PlayerColors,
    focus: ControlFocus,
    anchorX: Float?,
) {
    val cardWidth = when (chrome) { PlayerChrome.Touch -> 150.dp; PlayerChrome.Pointer -> 176.dp; PlayerChrome.Tv -> 156.dp }
    val entry = remember { FocusRequester() }
    val opensOn = remember { playing ?: 0 }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val cardPx = with(density) { cardWidth.roundToPx() }
        val middle = anchorX?.toInt() ?: with(density) { (maxWidth / 2).roundToPx() }
        val total = cardWidth * chapters.size + CardGap * (chapters.size - 1).coerceAtLeast(0) + EdgeRoom * 2
        val fits = total <= maxWidth
        // Under a button, the padding puts a card there and any card can be brought to it.
        val lead = if (anchorX == null) (middle - cardPx / 2).coerceAtLeast(0) else 0
        val state = rememberLazyListState(if (fits) 0 else opensOn, -lead)
        LaunchedEffect(lit) {
            if (lit == null) return@LaunchedEffect
            val seen = state.layoutInfo
            val card = seen.visibleItemsInfo.firstOrNull { it.index == lit }
            val inView = card != null && card.offset >= seen.viewportStartOffset && card.offset + card.size <= seen.viewportEndOffset
            if (!inView) state.animateScrollToItem(lit, -lead)
        }
        LazyRow(
            state = state,
            horizontalArrangement = Arrangement.spacedBy(CardGap),
            contentPadding = if (anchorX == null) PaddingValues(horizontal = EdgeRoom)
            else with(density) { middle.toDp() - cardWidth / 2 }.let {
                if (fits) PaddingValues(start = it.coerceIn(EdgeRoom, maxWidth - total + EdgeRoom), end = EdgeRoom)
                else PaddingValues(start = it.coerceAtLeast(EdgeRoom), end = (maxWidth - it - cardWidth).coerceAtLeast(EdgeRoom))
            },
        ) {
            itemsIndexed(chapters) { i, chapter ->
                ChapterCard(
                    chapter, number = i + 1, playing = i == playing, raised = i == lit,
                    onLit = { onLit(i) }, onSelect = { onSelect(chapter) },
                    thumbnail = thumbnail, colors = colors,
                    modifier = Modifier.width(cardWidth).then(if (i == opensOn) Modifier.focusRequester(entry) else Modifier).then(focus("chapter.$i")),
                )
            }
        }
    }
    if (chrome == PlayerChrome.Tv) FocusOnOpen(entry)
}

@Composable
private fun ChapterCard(
    chapter: OverlayChapter,
    number: Int,
    playing: Boolean,
    raised: Boolean,
    onLit: () -> Unit,
    onSelect: () -> Unit,
    thumbnail: (@Composable (startMs: Long) -> Unit)?,
    colors: PlayerColors,
    modifier: Modifier,
) {
    val lit = rememberLit()
    LaunchedEffect(lit.on) { if (lit.on) onLit() }
    Column(modifier.press(lit, role = Role.RadioButton, onClick = onSelect).semantics { selected = playing }) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(colors.raised)
                .then(if (raised) Modifier.border(3.dp, colors.primary, RoundedCornerShape(10.dp)) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (thumbnail != null) thumbnail(chapter.startMs)
            else Text("$number", style = MaterialTheme.typography.headlineSmall, color = colors.primaryFaint)
            if (playing) Text(
                "Playing",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onPrimary,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).background(colors.accent, RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 2.dp),
            )
        }
        Text(
            chapter.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (playing) colors.accent else colors.primary,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
        )
        Text(formatTime(chapter.startMs), style = MaterialTheme.typography.bodySmall, color = colors.primaryDim)
    }
}
