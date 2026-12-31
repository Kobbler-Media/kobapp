package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SkipNext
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
import androidx.compose.ui.unit.em
import dev.kobbler.app.data.StreamOption
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.rememberFocusOnAppear
import dev.kobbler.app.ui.detail.DetailActionRow
import dev.kobbler.app.ui.detail.RowAction
import dev.kobbler.app.ui.kobChromeInsets
import dev.kobbler.kobfocus.focusKeyGroup
import kotlinx.coroutines.flow.first

private val WideLayoutMin = 720.dp
private val OneLineMin = 560.dp

/** Somewhere else to go from a channel that isn't coming through. */
@Immutable
class WayOut(val key: String, val label: String, val icon: ImageVector, val onTake: () -> Unit)

/**
 * A failed playback, drawn over whatever the player last showed. [details] is the full
 * diagnostic, kept behind a toggle for reports.
 */
@Composable
fun PlaybackErrorPanel(
    title: String,
    reason: String,
    details: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    onRetry: (() -> Unit)? = null,
    want: WantAction? = null,
    alternatives: List<StreamOption> = emptyList(),
    onPickAlternative: (StreamOption) -> Unit = {},
    reportStatus: ReportStatus = ReportStatus.Idle,
    onRetryReport: (() -> Unit)? = null,
    waysOut: List<WayOut> = emptyList(),
) {
    val colors = KobappTheme.colors
    val type = KobappTheme.type
    val dimens = KobappTheme.dimens
    val accent = colors.accMovies
    var showDetails by remember(details) { mutableStateOf(false) }
    var showAlternatives by remember(alternatives) { mutableStateOf(false) }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .background(Brush.verticalGradient(listOf(colors.bg.copy(alpha = 0.72f), colors.bg.copy(alpha = 0.94f))))
            .windowInsetsPadding(kobChromeInsets),
    ) {
        val wide = maxWidth >= WideLayoutMin
        val gutter = if (wide) dimens.pageGutterTv * 2 else dimens.pageGutterPhone
        Column(
            Modifier
                .align(if (wide) Alignment.BottomStart else Alignment.Center)
                .padding(horizontal = gutter, vertical = dimens.s5)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .focusKeyGroup("playbackerror"),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(colors.err))
                Spacer(Modifier.size(dimens.s2))
                Text(
                    (eyebrow ?: "Playback").uppercase(),
                    style = type.labelSm.copy(letterSpacing = 0.14.em),
                    color = colors.textMd,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(dimens.s3))
            Text(title, style = if (wide) type.h1 else type.h2, color = colors.textHi)
            Spacer(Modifier.height(dimens.s2))
            Text(reason, style = type.body, color = colors.textMd)
            reportLine(reportStatus)?.let {
                Spacer(Modifier.height(dimens.s2))
                Text(it, style = type.caption, color = colors.textLo)
            }
            Spacer(Modifier.height(dimens.s5))

            val entry = rememberFocusOnAppear()
            val ways = listOfNotNull(
                onRetry?.let { RowAction("retry", "Try again", Icons.Outlined.Refresh, it) },
                *waysOut.map { RowAction(it.key, it.label, it.icon, it.onTake) }.toTypedArray(),
                alternatives.firstOrNull()?.let { next -> RowAction("tryanother", "Try another", Icons.Outlined.SkipNext, { onPickAlternative(next) }) },
            )
            val back = RowAction("back", "Back", Icons.AutoMirrored.Outlined.ArrowBack, onBack)
            val rest = listOfNotNull(
                RowAction("choose", "Choose a release", Icons.AutoMirrored.Outlined.PlaylistPlay, { showAlternatives = true })
                    .takeIf { alternatives.isNotEmpty() && !showAlternatives },
                want?.let { rememberWantAction(it) },
                // The report goes on its own; a button only when it could not be delivered.
                onRetryReport?.takeIf { reportStatus == ReportStatus.Failed }?.let { RowAction("report", "Retry report", Icons.Outlined.BugReport, it) },
                RowAction(
                    "details", if (showDetails) "Hide details" else "Details",
                    if (showDetails) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, { showDetails = !showDetails },
                ),
            )
            DetailActionRow(
                // Back stays in sight, whatever else has to go into More.
                actions = ways.take(1) + back + ways.drop(1) + rest,
                accent = accent,
                wide = this@BoxWithConstraints.maxWidth >= OneLineMin,
                modifier = Modifier.focusRequester(entry),
            )

            // The trace and the release list scroll; the actions above never leave the screen.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (showAlternatives) {
                    Spacer(Modifier.height(dimens.s4))
                    AlternativesSection(alternatives, accent, onPickAlternative)
                }
                if (showDetails) {
                    Spacer(Modifier.height(dimens.s4))
                    Diagnostic(details)
                }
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
