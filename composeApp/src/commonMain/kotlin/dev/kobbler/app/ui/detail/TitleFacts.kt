package dev.kobbler.app.ui.detail

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.TitleScores
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.bleedHorizontally
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvFocusGlow
import dev.kobbler.kobfocus.focusKey

internal typealias TitleFact = @Composable () -> Unit

/**
 * What is said under a title's name, in two lines: the scores and the bare facts, then [about] and
 * [release]. A fact the first line has no room for opens the second, where [about] gives way to it.
 */
@Composable
internal fun TitleFacts(
    facts: List<TitleFact?>,
    about: List<String?>,
    release: String? = null,
    scores: TitleFact? = null,
) {
    val first = listOfNotNull(scores) + facts.filterNotNull()
    val aboutLine = about.filterNot { it.isNullOrBlank() }.joinToString(" · ")
    val gap = if (LocalFormFactor.current == FormFactor.Phone) 11.dp else 14.dp
    Layout(
        content = {
            first.forEach { Box { it() } }
            if (aboutLine.isNotEmpty()) FactWords(aboutLine)
            if (release != null) FactWords(if (aboutLine.isEmpty()) release else "· $release")
        },
        modifier = Modifier.rowEndsHere(),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val gapPx = gap.roundToPx()
        val placed = measurables.take(first.size).map { it.measure(loose) }
        var used = 0
        val fits = placed.indexOfFirst { fact ->
            used += fact.width + if (used > 0) gapPx else 0
            used > constraints.maxWidth
        }.takeIf { it > 0 } ?: placed.size
        val words = measurables.drop(first.size)
        val spilt = placed.drop(fits)
        val taken = spilt.sumOf { it.width + gapPx }
        val last = if (release != null) words.last().measure(loose) else null
        val wordGap = WordGap.roundToPx()
        val aboutPlaced = if (aboutLine.isEmpty()) null else {
            val room = constraints.maxWidth - taken - (last?.let { it.width + wordGap } ?: 0)
            words.first().measure(loose.copy(maxWidth = room.coerceAtLeast(0)))
        }
        val top = placed.take(fits)
        val below = spilt + listOfNotNull(aboutPlaced, last)
        val topHeight = top.maxOfOrNull { it.height } ?: 0
        val belowHeight = below.maxOfOrNull { it.height } ?: 0
        val between = if (topHeight > 0 && belowHeight > 0) FactLineGap.roundToPx() else 0
        val topWidth = top.sumOf { it.width } + gapPx * (top.size - 1).coerceAtLeast(0)
        val belowWidth = taken + (aboutPlaced?.width ?: 0) + (last?.let { it.width + if (aboutPlaced != null) wordGap else 0 } ?: 0)
        layout(maxOf(topWidth, belowWidth).coerceIn(constraints.minWidth, constraints.maxWidth), topHeight + between + belowHeight) {
            var x = 0
            top.forEach {
                it.placeRelative(x, (topHeight - it.height) / 2)
                x += it.width + gapPx
            }
            x = 0
            below.forEach {
                it.placeRelative(x, topHeight + between + (belowHeight - it.height) / 2)
                x += it.width + if (it === aboutPlaced) wordGap else gapPx
            }
        }
    }
}

private val WordGap = 4.dp
private val FactLineGap = 8.dp

@Composable
private fun FactWords(text: String) =
    Text(text, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textHi, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** What others made of a title and the viewer's own stars, which pressing any of them opens. */
internal fun titleScores(tmdb: Float?, scores: TitleScores?, mine: MyRatingState?): TitleFact? {
    val theirs = scoreFacts(tmdb, scores)
    if (theirs.isEmpty() && mine == null) return null
    return {
        val gap = if (LocalFormFactor.current == FormFactor.Phone) 11.dp else 14.dp
        val focus = rememberTvFocusState()
        val press = if (mine == null) Modifier.padding(vertical = ScoreLineRoom) else Modifier
            .bleedHorizontally(ScoreInset)
            .focusKey("scores", entryEligible = false)
            .tvFocusGlow(focus, cornerRadiusDp = 8f, scale = TvFocusScale.Subtle)
            .clip(KobappTheme.shapes.small)
            .pointerHoverIcon(PointerIcon.Hand)
            .onFocusChanged { focus.isFocused = it.isFocused }
            .clickable(onClickLabel = "Rate", role = Role.Button) { mine.picking = true }
            .padding(horizontal = ScoreInset, vertical = ScoreLineRoom)
        Row(press, horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
            theirs.forEach { it() }
            val stars = mine?.stars
            when {
                stars != null -> MyStars(Lucide.StarFilled, "$stars", "You gave it $stars of $MaxStars")
                mine != null && theirs.isEmpty() -> MyStars(Lucide.Star, "Rate", "Rate")
            }
        }
    }
}

private val ScoreInset = 6.dp
private val ScoreLineRoom = 4.dp

@Composable
private fun MyStars(icon: ImageVector, text: String, spoken: String) = Row(
    Modifier.clearAndSetSemantics { contentDescription = spoken },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
) {
    Icon(icon, null, tint = KobappTheme.colors.action, modifier = Modifier.size(16.dp))
    Text(text, style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = KobappTheme.colors.textHi)
}

internal fun wordsFact(text: String?): TitleFact? = text?.takeIf { it.isNotBlank() }?.let { { FactWords(it) } }

internal fun certificateFact(rating: String?): TitleFact? = rating?.takeIf { it.isNotBlank() }?.let { value ->
    {
        Box(Modifier.border(1.dp, KobappTheme.colors.textLo, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 1.dp)) {
            Text(value, style = KobappTheme.type.caption, color = KobappTheme.colors.textHi, maxLines = 1)
        }
    }
}

internal fun runtimeFact(runtime: String?): TitleFact? = runtime?.takeIf { it.isNotBlank() }?.let { value ->
    {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(Lucide.Clock, null, tint = KobappTheme.colors.textHi, modifier = Modifier.size(15.dp))
            FactWords(value)
        }
    }
}
