package dev.kobbler.app.ui.dashboard.iptv

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.IptvAlwaysOn
import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.data.IptvEpgEntry
import dev.kobbler.app.data.IptvEvent
import dev.kobbler.app.data.IptvSource
import dev.kobbler.app.data.LiveFollow
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.rememberFocusOnAppear
import dev.kobbler.app.ui.dashboard.livetv.FollowStar
import dev.kobbler.app.ui.dashboard.livetv.Follows
import dev.kobbler.app.ui.dashboard.livetv.GuideCell
import dev.kobbler.app.ui.dashboard.livetv.GuideDialog
import dev.kobbler.app.ui.dashboard.livetv.PanelActions
import dev.kobbler.app.ui.dashboard.livetv.PanelArt
import dev.kobbler.app.ui.dashboard.livetv.PanelBody
import dev.kobbler.app.ui.dashboard.livetv.PanelButton
import dev.kobbler.app.ui.dashboard.livetv.PanelText
import dev.kobbler.app.ui.dashboard.livetv.PanelTitle
import dev.kobbler.app.ui.dashboard.livetv.guideTimeLabel
import dev.kobbler.app.ui.dashboard.livetv.localHhMm
import dev.kobbler.app.ui.dashboard.livetv.parseLiveInstant
import dev.kobbler.kobfocus.focusKeyGroup
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private const val MostStreams = 12
// Coverage is up before the start; past this the channel is still showing something else.
private val DoorsOpen = 15.minutes

internal class IptvActions(
    val onWatch: (IptvChannel) -> Unit,
    val onOpenChannel: (IptvChannel) -> Unit,
    val onToggleFavourite: (IptvChannel) -> Unit,
    val onMore: (IptvPick) -> Unit,
) {
    fun play(event: IptvEvent, now: Instant) {
        val best = event.channels.firstOrNull()
        if (event.isLive(now) && best != null) onWatch(best.toChannel()) else onMore(IptvPick.Event(event))
    }

    fun play(show: IptvAlwaysOn) {
        show.channels.firstOrNull()?.let { onWatch(it.toChannel()) }
    }

    fun play(channel: IptvChannel, cell: GuideCell?, now: Instant) {
        if (cell == null || cell.isOn(now)) onWatch(channel.playing(cell, now)) else onMore(IptvPick.Programme(channel, cell))
    }
}

/** The player names what is on from the channel it is handed. */
private fun IptvChannel.playing(cell: GuideCell?, now: Instant): IptvChannel {
    val show = cell?.showAt(now) ?: return this
    return copy(nowPlaying = IptvEpgEntry(show.id, show.title, show.synopsis, show.start.toString(), show.end.toString()))
}

@Composable
internal fun IptvPanel(pick: IptvPick, now: Instant, follows: Follows, actions: IptvActions, onDismiss: () -> Unit) {
    val watch = { channel: IptvChannel ->
        onDismiss()
        actions.onWatch(channel)
    }
    GuideDialog(onDismiss) {
        when (pick) {
            is IptvPick.Event -> EventPanel(pick.event, now, follows, watch)
            is IptvPick.Marathon -> MarathonPanel(pick.show, follows, watch)
            is IptvPick.Programme -> ProgrammePanel(pick, now, follows, actions, watch, onDismiss)
        }
    }
}

@Composable
private fun EventPanel(event: IptvEvent, now: Instant, follows: Follows, onWatch: (IptvChannel) -> Unit) {
    val entry = rememberFocusOnAppear()
    val starts = parseLiveInstant(event.startsAt)
    val open = event.isLive(now) || (starts != null && starts - now < DoorsOpen)
    PanelBody {
        PanelTitle(event.sides.ifEmpty { listOf(event.title) }.joinToString(" v "))
        PanelText(listOfNotNull(event.competition, starts?.let { (if (event.isLive(now)) "Started " else "Starts ") + guideTimeLabel(it) }).joinToString(" · "))
        event.followable.forEach { side -> FollowLine(side, LiveFollow.Contains, follows) }
        Streams(event.channels, entry, watchFirst = open, onWatch)
    }
}

@Composable
private fun MarathonPanel(show: IptvAlwaysOn, follows: Follows, onWatch: (IptvChannel) -> Unit) {
    PanelArt(show.imageUrl)
    PanelBody {
        PanelTitle(show.title)
        PanelText("Plays around the clock")
        FollowLine(show.title, LiveFollow.Title, follows)
        Streams(show.channels, rememberFocusOnAppear(), watchFirst = true, onWatch)
    }
}

@Composable
private fun ProgrammePanel(
    pick: IptvPick.Programme,
    now: Instant,
    follows: Follows,
    actions: IptvActions,
    onWatch: (IptvChannel) -> Unit,
    onDismiss: () -> Unit,
) {
    val entry = rememberFocusOnAppear()
    val (channel, cell) = pick
    val live = cell == null || cell.isOn(now)
    PanelArt(cell?.imageUrl)
    PanelBody {
        PanelTitle(cell?.title ?: iptvName(channel.name))
        PanelText(
            listOfNotNull(
                iptvName(channel.name).takeIf { cell != null },
                cell?.let { "${guideTimeLabel(it.start)} to ${it.end.localHhMm()}" },
                channel.category.takeIf { cell == null },
            ).joinToString(" · "),
        )
        cell?.shows?.singleOrNull()?.synopsis?.let { PanelText(it) }
        cell?.shows?.forEach { show -> FollowLine(show.title, LiveFollow.Title, follows, at = show.start.localHhMm().takeIf { cell.isRun }) }
        PanelActions {
            if (live) PanelButton("Watch", primary = true, focusRequester = entry) { onWatch(channel.playing(cell, now)) }
            PanelButton("Channel", icon = Icons.Outlined.CalendarMonth, focusRequester = entry.takeIf { !live }) {
                onDismiss()
                actions.onOpenChannel(channel)
            }
            PanelButton(
                if (channel.isFavourite) "Remove favourite" else "Add favourite",
                icon = if (channel.isFavourite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
            ) {
                onDismiss()
                actions.onToggleFavourite(channel)
            }
        }
    }
}

@Composable
private fun FollowLine(term: String, match: String, follows: Follows, at: String? = null) {
    val colors = KobappTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().focusKeyGroup("line.$term.$at")) {
        if (at != null) Text(at, style = KobappTheme.type.bodySm, color = colors.textLo, modifier = Modifier.width(52.dp))
        Text(if (at == null) "Follow $term" else term, style = KobappTheme.type.bodySm, color = colors.textHi, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        FollowStar(term, match, follows)
    }
}

/** Best source first: one button for that, and the rest by name for when it will not play. */
@Composable
private fun Streams(channels: List<IptvSource>, entry: FocusRequester, watchFirst: Boolean, onWatch: (IptvChannel) -> Unit) {
    val best = channels.firstOrNull() ?: return
    if (watchFirst) PanelActions { PanelButton("Watch", primary = true, focusRequester = entry) { onWatch(best.toChannel()) } }
    val rest = if (watchFirst) channels.drop(1) else channels
    if (rest.isEmpty()) return
    PanelText(if (watchFirst) "Other streams" else "Streams")
    rest.take(MostStreams).forEachIndexed { index, source ->
        PanelButton(source.name, focusRequester = entry.takeIf { !watchFirst && index == 0 }) { onWatch(source.toChannel()) }
    }
}
