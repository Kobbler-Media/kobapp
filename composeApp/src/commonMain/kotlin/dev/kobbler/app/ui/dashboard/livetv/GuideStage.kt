package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.kobbler.app.data.LiveFollow
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.focusKeyGroup
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private const val SettleMs = 120L

/** The programme the guide is about, large. It follows the selection once that holds still. */
@OptIn(FlowPreview::class)
@Composable
internal fun GuideStage(
    pick: () -> GuidePick?,
    model: GuideModel,
    metrics: GuideMetrics,
    roomy: Boolean,
    gutter: Dp,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
    tools: @Composable () -> Unit,
) {
    var shown by remember { mutableStateOf(pick()) }
    LaunchedEffect(Unit) {
        snapshotFlow { pick() }.collectLatest { next ->
            if (shown != null) delay(SettleMs)
            shown = next
            val show = next?.cell?.shows?.singleOrNull() ?: return@collectLatest
            val full = model.fullShow(show)
            if (full != show) shown = next.copy(cell = next.cell.copy(shows = listOf(full)))
        }
    }
    val bg = KobappTheme.colors.bg
    val tint by animateColorAsState(shown?.cell?.tint.surface(GuideLight.Stage), tween(500))
    Box(
        modifier
            .fillMaxWidth()
            .drawBehind { drawRect(Brush.verticalGradient(listOf(tint, bg))) },
    ) {
        StagePicture(shown?.cell?.imageUrl, Modifier.matchParentSize())
        Column(Modifier.fillMaxSize()) {
            header()
            Column(
                verticalArrangement = Arrangement.spacedBy(if (metrics.tv) 4.dp else 8.dp, Alignment.Bottom),
                modifier = Modifier.weight(1f).fillMaxWidth(if (metrics.tv) 0.56f else 0.6f).padding(start = gutter, bottom = if (metrics.tv) 10.dp else 12.dp),
            ) {
                shown?.let { StageText(it, model, metrics, roomy) }
            }
            tools()
        }
    }
}

@Composable
private fun StageText(pick: GuidePick, model: GuideModel, metrics: GuideMetrics, roomy: Boolean) {
    val colors = KobappTheme.colors
    val cell = pick.cell
    val show = cell?.shows?.singleOrNull()
    val clock = model.clock
    val live by remember(cell, clock) { derivedStateOf { cell == null || cell.isOn(clock.now) } }
    val status by remember(cell, clock) { derivedStateOf { cell?.let { stageStatus(it, clock.now) }.orEmpty() } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val logo = if (metrics.tv) DpSize(48.dp, 40.dp) else DpSize(66.dp, 56.dp)
        ChannelLabel(pick.channel.name, pick.channel.logoUrl, Modifier.height(logo.height).widthIn(max = 120.dp), Alignment.CenterStart, Modifier.size(logo))
        Text(
            listOfNotNull(pick.channel.lcn, status.ifEmpty { null }).joinToString(" · "),
            style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.Medium),
            color = colors.textMd,
            maxLines = 1,
        )
    }
    val title = KobappTheme.type.h1.copy(fontWeight = FontWeight.Bold, lineHeight = TextUnit.Unspecified)
    Text(
        cell?.title ?: pick.channel.name,
        style = title,
        color = colors.textHi,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = if (metrics.tv) 32.sp else 42.sp, stepSize = 2.sp),
        modifier = Modifier.height(if (metrics.tv) 44.dp else 58.dp).wrapContentHeight(),
    )
    val facts = if (cell == null) NoListings else listOfNotNull(
        "${cell.start.localHhMm()} to ${cell.end.localHhMm()}",
        show?.episode,
        cell.shows.flatMap { it.genres }.distinct().take(3).joinToString(", ").ifEmpty { null },
    ).joinToString(" · ")
    StageLine(facts, KobappTheme.type.bodySm.copy(fontWeight = FontWeight.Medium))
    val problem = model.recordings.problem?.takeIf { it.first == show?.id }?.second
    val about = when {
        cell == null -> "This channel sends no guide, but you can still watch it."
        cell.isRun -> cell.shows.joinToString(", ") { "${it.start.localHhMm()} ${it.title}" }
        else -> show?.synopsis
    }
    if (problem != null) StageLine(problem, KobappTheme.type.bodySm, colors.err)
    else if (roomy && !about.isNullOrBlank()) StageLine(about, KobappTheme.type.bodySm, lines = 2)
    if (metrics.tv) StageKeys(pick, live, model) else StageActions(pick, live, model)
}

@Composable
private fun StageLine(text: String, style: TextStyle, color: Color = KobappTheme.colors.textMd, lines: Int = 1) {
    Text(text, style = style, color = color, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

private fun stageStatus(cell: GuideCell, now: Instant): String = when {
    cell.isOn(now) -> "On now, ${timeUntil(cell.end, now)} left"
    cell.end <= now -> "Finished"
    cell.start - now < 12.hours -> "Starts in ${timeUntil(cell.start, now)}"
    else -> cell.start.localDayLabel()
}

@Composable
private fun StageKeys(pick: GuidePick, live: Boolean, model: GuideModel) {
    val colors = KobappTheme.colors
    val more = when {
        pick.cell == null -> "Channel"
        pick.cell.shows.any(model.recordings::isSet) -> "Recording set, change or follow"
        else -> "Record or follow"
    }
    val text = buildAnnotatedString {
        fun key(name: String, does: String) {
            withStyle(SpanStyle(color = colors.textHi, fontWeight = FontWeight.SemiBold)) { append(name) }
            append(" $does      ")
        }
        if (live) {
            key("OK", "Watch")
            key("Hold OK", more)
        } else {
            key("OK", more)
        }
    }
    Text(text, style = KobappTheme.type.caption, color = colors.textLo, maxLines = 1)
}

@Composable
private fun StageActions(pick: GuidePick, live: Boolean, model: GuideModel) {
    val colors = KobappTheme.colors
    val show = pick.cell?.shows?.singleOrNull()
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp).focusKeyGroup("stage")) {
        if (live) PanelButton("Watch", primary = true, chrome = true) { model.onWatch(pick.channel) }
        if (show != null && show.recordable && show.end > model.clock.now) {
            val recording = model.recordings.isSet(show)
            PanelButton(
                if (recording) "Cancel recording" else "Record",
                icon = if (recording) Icons.Outlined.Close else Icons.Filled.FiberManualRecord,
                tint = colors.err.takeIf { !recording },
                enabled = !model.recordings.isBusy(show),
                chrome = true,
            ) { model.recordings.toggle(show) }
        }
        if (show != null) {
            val followed = model.follows.isFollowed(show.matchTitle)
            PanelButton(
                if (followed) "Following" else "Follow",
                icon = if (followed) Icons.Filled.Star else Icons.Outlined.StarBorder,
                tint = colors.action.takeIf { followed },
                chrome = true,
            ) { model.follows.toggle(show.title, LiveFollow.Title) }
        }
        PanelButton(if (pick.cell?.isRun == true) "${pick.cell.shows.size} short shows" else "More", chrome = true) { model.panel = pick }
    }
}

/** Art on the right, worn away towards the text and the guide below it. */
@Composable
private fun StagePicture(url: String?, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.CenterEnd) {
        Crossfade(url, animationSpec = tween(350), modifier = Modifier.fillMaxHeight().aspectRatio(16f / 9f, matchHeightConstraintsFirst = true)) { shown ->
            if (shown != null) {
                AsyncImage(
                    model = shown,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithCache {
                            val sideways = Brush.horizontalGradient(0f to Color.Transparent, 0.42f to Color.Black)
                            val down = Brush.verticalGradient(0.62f to Color.Black, 1f to Color.Transparent)
                            onDrawWithContent {
                                drawContent()
                                drawRect(sideways, blendMode = BlendMode.DstIn)
                                drawRect(down, blendMode = BlendMode.DstIn)
                            }
                        },
                )
            }
        }
    }
}
