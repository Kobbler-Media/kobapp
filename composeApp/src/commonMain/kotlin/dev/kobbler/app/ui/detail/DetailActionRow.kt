package dev.kobbler.app.ui.detail

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.kobbler.kobfocus.focusInert
import dev.kobbler.kobfocus.focusKeyGroup

private val UnderLeadCell = 64.dp
private const val UnderLeadMax = 5

/** On an upright phone the lead has the page's width, as does what stands out beside it, and the rest stand under them as captioned icons. */
@Composable
internal fun DetailActionRow(
    actions: List<RowAction>,
    accent: Color,
    wide: Boolean,
    modifier: Modifier = Modifier,
    exitDown: FocusRequester? = null,
) {
    // Left has nothing of the row's own to reach, and geometry found the cast or the foot of
    // the page instead. Cancelling hands the press to the scaffold, which opens the rail.
    val exits = Modifier.focusProperties {
        onExit = {
            when (requestedFocusDirection) {
                FocusDirection.Down -> exitDown?.requestFocus()
                FocusDirection.Left -> cancelFocusChange()
                else -> Unit
            }
        }
    }
    // Every control is composed, not just those that fit: entry focus is handed out from what
    // registered during composition, and a lead composed only once measured lost it to the
    // season strip below. What does not fit is left unplaced, but an unplaced node is still
    // in the semantics and focus trees, so it is taken out of both.
    var fits by remember { mutableIntStateOf(Int.MAX_VALUE) }
    val ordered = actions.sortedBy { it.tucked }
    val offered = ordered.count { !it.tucked }
    val tucking = offered < ordered.size
    val shown = fits.coerceAtMost(offered)
    val full = if (!wide && ordered.getOrNull(1)?.prominent == true) 2 else 1
    val hidden: (Boolean) -> Modifier = { off -> (if (off) Modifier.clearAndSetSemantics { } else Modifier).focusInert(off) }
    val gap = 12.dp
    Layout(
        modifier = modifier.fillMaxWidth().focusKeyGroup("actions").then(exits).focusGroup(),
        content = {
            ordered.forEachIndexed { i, action ->
                key(action.key) {
                    Box(hidden(i >= shown), propagateMinConstraints = true) {
                        CompositionLocalProvider(LocalActionsUnderLead provides (!wide && i >= full)) {
                            RowActionControl(action, lead = i == 0, accent, if (i < full && !wide) Modifier.fillMaxWidth() else Modifier)
                        }
                    }
                }
            }
            Box(hidden(shown >= ordered.size)) {
                CompositionLocalProvider(LocalActionsUnderLead provides !wide) {
                    OverflowActions(accent = accent, labelled = true) { close -> ordered.drop(shown).forEach { RowActionMenuEntry(it, accent, close) } }
                }
            }
        },
    ) { measurables, constraints ->
        if (actions.isEmpty()) return@Layout layout(0, 0) { }
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val gapPx = gap.roundToPx()
        if (!wide && constraints.hasBoundedWidth) {
            val max = constraints.maxWidth
            val others = offered - full
            val cells = (max / UnderLeadCell.roundToPx()).coerceIn(1, UnderLeadMax)
            val placed = if (!tucking && others <= cells) others else others.coerceAtMost(cells - 1)
            fits = full + placed
            val leads = measurables.take(full).map { it.measure(loose.copy(minWidth = max)) }
            val leadsHeight = leads.sumOf { it.height } + gapPx * (full - 1)
            val placeLeads: Placeable.PlacementScope.() -> Unit = {
                var y = 0
                leads.forEach {
                    it.place(0, y)
                    y += it.height + gapPx
                }
            }
            val under = measurables.subList(full, full + placed) + listOfNotNull(measurables.last().takeIf { tucking || placed < others })
            if (under.isEmpty()) return@Layout layout(max, leadsHeight, placementBlock = placeLeads)
            val cell = max / under.size
            val buttons = under.map { it.measure(loose.copy(minWidth = cell, maxWidth = cell)) }
            val top = leadsHeight + gapPx
            return@Layout layout(max, top + buttons.maxOf { it.height }) {
                placeLeads()
                buttons.forEachIndexed { i, button -> button.placeRelative(i * cell, top) }
            }
        }
        val lead = measurables.first()
        val rest = measurables.subList(1, ordered.size).map { it.measure(loose) }
        val more = measurables.last().measure(loose)
        val widths = listOf(lead.maxIntrinsicWidth(loose.maxHeight)) + rest.map { it.width }
        fun span(count: Int) = widths.take(count).sum() + gapPx * (count - 1)
        val bounded = constraints.hasBoundedWidth
        val max = constraints.maxWidth
        val count = when {
            !bounded || (!tucking && span(offered) <= max) -> offered
            else -> ((if (tucking) offered else offered - 1) downTo 1).firstOrNull { span(it) + gapPx + more.width <= max } ?: 1
        }
        fits = count
        val overflowing = count < ordered.size
        val others = (1 until count).sumOf { widths[it] + gapPx } + if (overflowing) gapPx + more.width else 0
        val room = if (bounded) (max - others).coerceAtLeast(0) else widths[0]
        val leadPlaceable = lead.measure(
            loose.copy(maxWidth = room.coerceAtLeast(0)),
        )
        val row = listOf(leadPlaceable) + rest.take(count - 1) + listOfNotNull(more.takeIf { overflowing })
        val height = row.maxOf { it.height }
        val used = row.sumOf { it.width } + gapPx * (row.size - 1)
        val width = used.coerceIn(constraints.minWidth, constraints.maxWidth)
        layout(width, height) {
            var x = 0
            row.forEach {
                it.placeRelative(x, (height - it.height) / 2)
                x += it.width + gapPx
            }
        }
    }
}
