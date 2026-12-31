package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.kobbler.app.data.TitleChoices
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.ReleasePeriod
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.ChoiceList
import dev.kobbler.app.ui.components.ChoiceRow
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.KobDialog
import dev.kobbler.app.ui.components.KobChip
import dev.kobbler.app.ui.components.KobChipStyle
import dev.kobbler.kobfocus.focusKey

private class Choice(val label: String, val filter: TitleFilter)

private class FilterChip(val title: String, val label: String, val narrowed: Boolean, val choices: List<Choice>)

private fun chips(now: TitleFilter, offered: TitleChoices): List<FilterChip> {
    val plain = TitleFilter(now.list)
    val services = if (now.list.byService) offered.services else emptyList()
    fun scoreLabel(n: Int?) = n?.let { "$it+" } ?: "Any score"
    fun votesLabel(n: Int) = if (n == 0) "Any votes" else "$n+ votes"
    return listOf(
        FilterChip(
            "Genre", now.genre ?: "Genre", now.genre != null,
            listOf(Choice("All genres", now.copy(genre = null))) + offered.genres.map { Choice(it, now.copy(genre = it)) },
        ),
        FilterChip("Released", now.period.label, now.period != plain.period, ReleasePeriod.entries.map { Choice(it.label, now.copy(period = it)) }),
        FilterChip("Score", scoreLabel(now.minScore), now.minScore != null, listOf(null, 5, 6, 7, 8).map { Choice(scoreLabel(it), now.copy(minScore = it)) }),
        FilterChip("Votes", votesLabel(now.minVotes), now.minVotes != plain.minVotes, listOf(0, 10, 50, 500).map { Choice(votesLabel(it), now.copy(minVotes = it)) }),
        FilterChip(
            "Service", services.find { it.id == now.serviceId }?.name ?: "Any service", now.serviceId != null,
            listOf(Choice("Any service", now.copy(serviceId = null))) + services.map { Choice(it.name, now.copy(serviceId = it.id)) },
        ),
        FilterChip("Sort", now.sort?.label.orEmpty(), now.sort != plain.sort, now.list.sorts.map { Choice(it.label, now.copy(sort = it)) }),
    ).filter { it.choices.size > 1 }
}

@Composable
internal fun DiscoverListFilters(filter: TitleFilter, offered: TitleChoices, accent: Color, onPick: (TitleFilter) -> Unit) {
    var open by remember { mutableStateOf<String?>(null) }
    val chips = remember(filter, offered) { chips(filter, offered) }
    val phone = LocalFormFactor.current == FormFactor.Phone
    val shown: @Composable () -> Unit = {
        chips.forEach { chip ->
            KobChip(
                text = chip.label,
                style = if (chip.narrowed) KobChipStyle.AccentTint else KobChipStyle.Default,
                accent = accent,
                modifier = (if (phone) Modifier.minimumInteractiveComponentSize() else Modifier)
                    .focusKey("filter.${chip.title}", entryEligible = false),
                onClick = { open = chip.title },
            )
        }
    }
    val spacing = Arrangement.spacedBy(8.dp)
    if (phone) {
        val gutter = KobappTheme.dimens.pageGutterPhone
        Row(
            Modifier.runPastEnd(gutter).horizontalScroll(rememberScrollState()).padding(end = gutter),
            horizontalArrangement = spacing,
        ) { shown() }
    } else {
        FlowRow(horizontalArrangement = spacing, verticalArrangement = spacing) { shown() }
    }
    chips.firstOrNull { it.title == open }?.let { chip ->
        ChoiceDialog(chip, filter, accent, onDismiss = { open = null }) {
            open = null
            onPick(it)
        }
    }
}

/** Scrolls out to the screen's edge, over the page's gutter, instead of stopping short of it. */
private fun Modifier.runPastEnd(gutter: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.offset(horizontal = gutter.roundToPx()))
    layout(constraints.constrainWidth(placeable.width - gutter.roundToPx()), placeable.height) { placeable.placeRelative(0, 0) }
}

@Composable
private fun ChoiceDialog(chip: FilterChip, now: TitleFilter, accent: Color, onDismiss: () -> Unit, onPick: (TitleFilter) -> Unit) {
    val colors = KobappTheme.colors
    KobDialog(
        title = chip.title,
        onDismiss = onDismiss,
        confirmButton = {
            KobButton(onClick = onDismiss, style = KobButtonStyle.Ghost, modifier = Modifier.focusKey("choice.cancel")) {
                Text("Cancel", color = colors.textHi, style = KobappTheme.type.body)
            }
        },
    ) {
        ChoiceList {
            chip.choices.forEach { choice ->
                ChoiceRow(
                    label = choice.label,
                    detail = null,
                    selected = choice.filter == now,
                    accent = accent,
                    focusKeyName = "choice.${choice.label}",
                    preferredEntry = choice.filter == now,
                    onClick = { onPick(choice.filter) },
                )
            }
        }
    }
}
