package dev.kobbler.app.ui.detail

import androidx.compose.runtime.Immutable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor

@Composable
internal fun DetailTitle(title: String, logoUrl: String?) {
    if (logoUrl.isNullOrBlank()) return DetailTitle(title)
    var failed by remember(logoUrl) { mutableStateOf(false) }
    if (failed) return DetailTitle(title)
    val (width, height) = when (LocalFormFactor.current) {
        FormFactor.Phone -> 260.dp to 84.dp
        FormFactor.TV -> 340.dp to 90.dp
        FormFactor.Desktop -> 460.dp to 130.dp
    }
    // The full height is held from the start, so the page below does not move when the logo lands.
    AsyncImage(
        model = logoUrl,
        contentDescription = title,
        contentScale = ContentScale.Fit,
        alignment = Alignment.BottomStart,
        onError = { failed = true },
        modifier = Modifier.widthIn(max = width).fillMaxWidth().height(height),
    )
}

@Composable
internal fun DetailTitle(title: String) = Text(title, style = KobappTheme.displayTitle, color = KobappTheme.colors.textHi)

/** One fact of a title. Only two [plain] ones side by side need a dot to tell them apart. */
@Immutable
internal class MetaItem(val plain: Boolean = false, val content: @Composable () -> Unit)

/**
 * The facts under a title, wrapping as they must. A dot separates two facts only when they
 * share a line: carried by either neighbour, a wrap left one dangling at an end.
 */
@Composable
internal fun DetailMeta(vararg items: MetaItem?) {
    val present = items.filterNotNull()
    Layout(
        content = {
            present.forEach { it.content() }
            repeat((present.size - 1).coerceAtLeast(0)) { MetaDot() }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val facts = measurables.take(present.size).map { it.measure(loose) }
        val dots = measurables.drop(present.size).map { it.measure(loose) }
        val gap = MetaGap.roundToPx()
        val bareGap = MetaBareGap.roundToPx()
        val dotted = { i: Int -> present[i - 1].plain && present[i].plain }
        val space = { i: Int -> if (dotted(i)) gap + dots[i - 1].width + gap else bareGap }
        val lineGap = MetaLineGap.roundToPx()
        class Line(val start: Int, var end: Int, var width: Int, var height: Int)
        val lines = mutableListOf<Line>()
        facts.forEachIndexed { i, fact ->
            val line = lines.lastOrNull()
            val joined = if (line == null) 0 else line.width + space(i) + fact.width
            if (line == null || joined > constraints.maxWidth) {
                lines += Line(i, i, fact.width, fact.height)
            } else {
                line.end = i
                line.width = joined
                line.height = maxOf(line.height, fact.height)
            }
        }
        val width = lines.maxOfOrNull { it.width } ?: 0
        val height = lines.sumOf { it.height } + lineGap * (lines.size - 1).coerceAtLeast(0)
        layout(width, height) {
            var y = 0
            lines.forEach { line ->
                var lx = 0
                for (i in line.start..line.end) {
                    if (i > line.start) {
                        val dot = dots[i - 1]
                        if (dotted(i)) dot.place(lx + gap, y + (line.height - dot.height) / 2)
                        lx += space(i)
                    }
                    val fact = facts[i]
                    fact.place(lx, y + (line.height - fact.height) / 2)
                    lx += fact.width
                }
                y += line.height + lineGap
            }
        }
    }
}

private val MetaGap = 6.dp
private val MetaBareGap = 14.dp
private val MetaLineGap = 6.dp

internal fun metaText(text: String?, color: Color? = null): MetaItem? =
    text?.takeIf { it.isNotBlank() }?.let { value -> MetaItem(plain = true) { MetaWords(value, color) } }

internal fun metaBadge(badge: (@Composable () -> Unit)?): MetaItem? = badge?.let { MetaItem(content = it) }

internal fun metaCertificate(rating: String?, color: Color? = null): MetaItem? = rating?.takeIf { it.isNotBlank() }?.let { value ->
    MetaItem {
        Box(Modifier.border(1.dp, KobappTheme.colors.textLo, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 1.dp)) {
            Text(value, style = KobappTheme.type.caption, color = color ?: KobappTheme.colors.textMd)
        }
    }
}

internal fun metaRuntime(runtime: String?, color: Color? = null): MetaItem? = runtime?.takeIf { it.isNotBlank() }?.let { value ->
    MetaItem {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(Icons.Outlined.Schedule, null, tint = color ?: KobappTheme.colors.textMd, modifier = Modifier.size(15.dp))
            MetaWords(value, color)
        }
    }
}

@Composable
private fun MetaWords(text: String, color: Color?) =
    Text(text, style = KobappTheme.type.bodySm, color = color ?: KobappTheme.colors.textMd)

/** Where a film can be seen, said once and quietly under its facts. */
@Composable
internal fun ReleaseLine(text: String) = Text(text, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textMd)
