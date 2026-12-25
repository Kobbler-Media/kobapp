package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.ReleaseChoices
import dev.kobbler.app.data.ReleaseFilter
import dev.kobbler.app.data.ReleasePeriod
import dev.kobbler.app.data.ReleaseSort
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.ChoiceRow
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.KobChip
import dev.kobbler.app.ui.components.KobChipStyle
import dev.kobbler.kobfocus.focusKey

private class Choice(val label: String, val filter: ReleaseFilter)

private class FilterChip(val title: String, val label: String, val narrowed: Boolean, val choices: List<Choice>)

private fun chips(now: ReleaseFilter, offered: ReleaseChoices): List<FilterChip> {
    val plain = ReleaseFilter()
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
            "Service", now.service?.name ?: "Any service", now.service != null,
            listOf(Choice("Any service", now.copy(service = null))) + offered.services.map { Choice(it.name, now.copy(service = it)) },
        ),
        FilterChip("Sort", now.sort.label, now.sort != plain.sort, ReleaseSort.entries.map { Choice(it.label, now.copy(sort = it)) }),
    ).filter { it.choices.size > 1 }
}

@Composable
internal fun NewReleasesFilters(filter: ReleaseFilter, offered: ReleaseChoices, accent: Color, onPick: (ReleaseFilter) -> Unit) {
    var open by remember { mutableStateOf<String?>(null) }
    val chips = remember(filter, offered) { chips(filter, offered) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        chips.forEach { chip ->
            KobChip(
                text = chip.label,
                style = if (chip.narrowed) KobChipStyle.AccentTint else KobChipStyle.Default,
                accent = accent,
                modifier = Modifier.focusKey("filter.${chip.title}", entryEligible = false),
                onClick = { open = chip.title },
            )
        }
    }
    chips.firstOrNull { it.title == open }?.let { chip ->
        ChoiceDialog(chip, filter, accent, onDismiss = { open = null }) {
            open = null
            onPick(it)
        }
    }
}

@Composable
private fun ChoiceDialog(chip: FilterChip, now: ReleaseFilter, accent: Color, onDismiss: () -> Unit, onPick: (ReleaseFilter) -> Unit) {
    val colors = KobappTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(chip.title, color = colors.textHi, style = KobappTheme.type.h3) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
        },
        confirmButton = {
            KobButton(onClick = onDismiss, style = KobButtonStyle.Ghost, modifier = Modifier.focusKey("choice.cancel")) {
                Text("Cancel", color = colors.textHi, style = KobappTheme.type.body)
            }
        },
        containerColor = colors.elev1,
        titleContentColor = colors.textHi,
        textContentColor = colors.textMd,
    )
}
