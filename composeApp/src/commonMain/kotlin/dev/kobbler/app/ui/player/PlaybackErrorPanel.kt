package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.rememberFocusOnAppear
import dev.kobbler.app.ui.detail.DetailActionRow
import dev.kobbler.app.ui.detail.RowAction
import dev.kobbler.app.ui.detail.leadThen
import dev.kobbler.kobfocus.focusKeyGroup
import dev.kobbler.kobplayer.ui.TitleBranding

private val OneLineMin = 560.dp

/** Somewhere else to go from a channel that isn't coming through. */
@Immutable
class WayOut(val key: String, val label: String, val icon: ImageVector, val onTake: () -> Unit)

/**
 * A failed playback, in the corner its start was announced in, over whatever is behind: [shaded] where
 * that is the player's last frame. [details] is the full diagnostic, kept behind a toggle for reports.
 */
@Composable
fun PlaybackErrorPanel(
    title: String,
    reason: String,
    details: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    name: String? = null,
    logoUrl: String? = null,
    shaded: Boolean = true,
    onRetry: (() -> Unit)? = null,
    onTryAnother: (() -> Unit)? = null,
    onChooseStream: (() -> Unit)? = null,
    want: WantAction? = null,
    reportStatus: ReportStatus = ReportStatus.Idle,
    onRetryReport: (() -> Unit)? = null,
    waysOut: List<WayOut> = emptyList(),
) {
    val colors = KobappTheme.colors
    val type = KobappTheme.type
    val dimens = KobappTheme.dimens
    var showDetails by remember(details) { mutableStateOf(false) }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            // Only being there keeps presses from what is under it. Consuming them would also cancel one on its own buttons.
            .pointerInput(Unit) { }
            .then(if (shaded) Modifier.background(Brush.verticalGradient(listOf(colors.bg.copy(alpha = 0.6f), colors.bg.copy(alpha = 0.94f)))) else Modifier),
    ) {
        val wide = maxWidth >= OneLineMin
        PlayerCorner(Modifier.focusKeyGroup("playbackerror")) {
            if (name != null) {
                TitleBranding(logoUrl, name, alignment = Alignment.BottomStart, breathing = false, color = colors.textHi)
                Spacer(Modifier.height(dimens.s4))
            }
            Text(title, style = if (name == null) type.h1 else type.h3, color = colors.textHi)
            Spacer(Modifier.height(dimens.s1))
            Text(reason, style = type.body, color = colors.textHi)
            reportLine(reportStatus)?.let {
                Spacer(Modifier.height(dimens.s2))
                Text(it, style = type.bodySm, color = colors.textMd)
            }
            Spacer(Modifier.height(dimens.s5))

            val entry = rememberFocusOnAppear()
            val actions = listOfNotNull(
                onRetry?.let { RowAction("retry", "Try again", Lucide.RefreshCw, it) },
                *waysOut.map { RowAction(it.key, it.label, it.icon, it.onTake) }.toTypedArray(),
                onTryAnother?.let { RowAction("tryanother", "Try another stream", Lucide.SkipForward, it) },
                onChooseStream?.let { RowAction("choose", CHOOSE_STREAM, Lucide.ListVideo, it, caption = "All streams") },
                RowAction("back", "Back", Lucide.ChevronLeft, onBack),
                want?.let { rememberWantAction(it) },
                // The report goes on its own; a button only when it could not be delivered.
                onRetryReport?.takeIf { reportStatus == ReportStatus.Failed }?.let { RowAction("report", "Retry report", Lucide.Bug, it) },
                RowAction(
                    "details", if (showDetails) "Hide details" else "Details",
                    if (showDetails) Lucide.ChevronUp else Lucide.ChevronDown, { showDetails = !showDetails },
                ),
            )
            DetailActionRow(
                // Back stays in sight, whatever else has to go into More.
                actions.leadThen(wide, "choose", "back", *waysOut.map { it.key }.toTypedArray(), "want"),
                colors.accMovies,
                wide,
                Modifier.focusRequester(entry),
            )

            // The trace scrolls; the actions above never leave the screen.
            if (showDetails) Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Spacer(Modifier.height(dimens.s4))
                Diagnostic(details)
            }
        }
    }
}

private fun reportLine(status: ReportStatus): String? = when (status) {
    ReportStatus.Idle -> null
    ReportStatus.Sending -> "Reporting this to the server…"
    ReportStatus.Sent -> "Reported to the server"
    ReportStatus.Failed -> "Couldn't reach the server to report this"
}

@Composable
private fun Diagnostic(details: String) {
    val colors = KobappTheme.colors
    val shape = RoundedCornerShape(KobappTheme.dimens.r3)
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 240.dp)
            .clip(shape)
            .background(colors.elev1.copy(alpha = 0.92f))
            .border(1.dp, colors.lineSoft, shape)
            .verticalScroll(rememberScrollState())
            .padding(KobappTheme.dimens.s3),
    ) {
        SelectionContainer {
            Text(details, style = KobappTheme.type.caption.copy(fontFamily = FontFamily.Monospace), color = colors.textMd)
        }
    }
}
