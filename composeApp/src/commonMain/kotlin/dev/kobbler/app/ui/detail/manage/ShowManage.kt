package dev.kobbler.app.ui.detail.manage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.ui.components.ConfirmDialog
import dev.kobbler.app.ui.detail.KidsAccessState
import dev.kobbler.app.ui.detail.ShowWantState
import dev.kobbler.app.ui.detail.isWantedNow
import dev.kobbler.app.ui.detail.wantModeHelp
import dev.kobbler.app.ui.detail.wantModeLabel

/** What whoever looks after the library does with a show, kept apart from watching it. */
@Composable
internal fun ShowManage(
    show: TvShow,
    want: ShowWantState,
    wantOverrides: SnapshotStateMap<String, Boolean>,
    kids: KidsAccessState?,
    modifier: Modifier = Modifier,
) {
    var confirming by remember { mutableStateOf(false) }
    val missing = show.regularEpisodes.filter { it.filePath == null }
    val wanted = show.seasons.flatMap { it.episodes }.filter { it.filePath == null && it.isWantedNow(wantOverrides) }
    ManageGrid(modifier) {
        ManageCard("Want this show") {
            ManageNote(wantModeHelp(want.mode))
            ManageButtons { ManageButton("wantmode", wantModeLabel(want.mode), { want.picking = true }) }
        }
        ManageCard("Wanted episodes") {
            ManageNote(
                when (missing.size) {
                    0 -> "Every episode is in your library"
                    1 -> "1 episode is not in your library"
                    else -> "${missing.size} episodes are not in your library"
                },
            )
            ManageButtons {
                ManageButton("wantmissing", "Want all missing", want::wantMissing, enabled = missing.isNotEmpty())
                ManageButton("unwantall", "Remove all from Wanted…", { confirming = true }, enabled = wanted.isNotEmpty())
            }
        }
        if (kids != null) KidsCard(kids)
    }
    if (confirming) {
        ConfirmDialog(
            title = "Remove every episode from Wanted?",
            body = "${show.title} stops being searched for. What is already in your library is not touched.",
            confirmLabel = "Remove from Wanted",
            danger = false,
            onConfirm = {
                confirming = false
                want.unwant(wanted.mapNotNull { it.id }, wantOverrides)
            },
            onDismiss = { confirming = false },
        )
    }
}
