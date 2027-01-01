package dev.kobbler.app.ui.detail.manage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.kobbler.app.ui.components.ConfirmDialog
import dev.kobbler.app.ui.detail.KidsAccessState
import dev.kobbler.app.ui.detail.wantModeHelp
import dev.kobbler.app.ui.detail.wantModeLabel

/** What whoever looks after the library does with a show, kept apart from watching it. */
@Composable
internal fun ShowManage(
    title: String,
    mode: String,
    missing: Int,
    wanted: Int,
    onPickMode: () -> Unit,
    onWantMissing: () -> Unit,
    onUnwantAll: () -> Unit,
    kids: KidsAccessState?,
    modifier: Modifier = Modifier,
) {
    var confirming by remember { mutableStateOf(false) }
    ManageGrid(modifier) {
        ManageCard("Want this show") {
            ManageNote(wantModeHelp(mode))
            ManageButtons { ManageButton("wantmode", wantModeLabel(mode), onPickMode) }
        }
        ManageCard("Wanted episodes") {
            ManageNote(
                when (missing) {
                    0 -> "Every episode is in your library"
                    1 -> "1 episode is not in your library"
                    else -> "$missing episodes are not in your library"
                },
            )
            ManageButtons {
                ManageButton("wantmissing", "Want all missing", onWantMissing, enabled = missing > 0)
                ManageButton("unwantall", "Remove all from Wanted…", { confirming = true }, enabled = wanted > 0)
            }
        }
        if (kids != null) KidsCard(kids)
    }
    if (confirming) {
        ConfirmDialog(
            title = "Remove every episode from Wanted?",
            body = "$title stops being searched for. What is already in your library is not touched.",
            confirmLabel = "Remove from Wanted",
            danger = false,
            onConfirm = {
                confirming = false
                onUnwantAll()
            },
            onDismiss = { confirming = false },
        )
    }
}
