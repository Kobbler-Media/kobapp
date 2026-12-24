package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.LiveFollow
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.rememberFocusOnAppear
import dev.kobbler.kobfocus.focusKeyGroup

@Composable
internal fun ProgrammePanel(pick: GuidePick, model: GuideModel) {
    val close = { model.panel = null }
    val cell = pick.cell
    val single = cell?.shows?.singleOrNull()
    val show by produceState(single, single) { single?.let { value = model.fullShow(it) } }
    val now = model.clock.now
    val live = cell == null || cell.isOn(now)
    val entry = rememberFocusOnAppear()
    GuideDialog(onDismiss = close) {
        PanelArt(show?.imageUrl ?: cell?.imageUrl)
        PanelBody {
            PanelTitle(cell?.title ?: pick.channel.name)
            PanelText(
                listOfNotNull(
                    pick.channel.name.takeIf { cell != null },
                    cell?.let { "${it.start.localHhMm()} to ${it.end.localHhMm()}" },
                    cell?.takeIf { it.isOn(now) }?.let { "${timeUntil(it.end, now)} left" },
                    cell?.takeIf { !it.start.isLocalToday() }?.start?.localDayLabel(),
                    show?.episode,
                    cell?.takeIf { it.isRun }?.let { "${it.shows.size} short shows" },
                    show?.genres?.takeIf { it.isNotEmpty() }?.joinToString(", "),
                ).joinToString(" · "),
            )
            show?.synopsis?.let { PanelText(it) }
            if (cell != null && cell.isRun) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    cell.shows.forEach { RunShow(it, model, ended = it.end <= now) }
                }
            }
            val problem = model.recordings.problem?.takeIf { (id, _) -> cell?.shows.orEmpty().any { it.id == id } }
            if (problem != null) PanelText(problem.second, KobappTheme.colors.err)
            PanelActions {
                if (live) {
                    PanelButton("Watch", primary = true, focusRequester = entry) {
                        close()
                        model.onWatch(pick.channel)
                    }
                }
                val one = show
                if (one != null && one.recordable && one.end > now) {
                    val recording = model.recordings.isSet(one)
                    PanelButton(
                        if (recording) "Cancel recording" else "Record",
                        icon = if (recording) Icons.Outlined.Close else Icons.Filled.FiberManualRecord,
                        tint = if (recording) null else KobappTheme.colors.err,
                        enabled = !model.recordings.isBusy(one),
                        focusRequester = entry.takeIf { !live },
                    ) { model.recordings.toggle(one) }
                }
                if (one != null) FollowButton(one, model.follows)
                if (one != null && one.recordable && model.onSeriesRule != null) {
                    PanelButton("Record the series", icon = Icons.Outlined.BookmarkAdd) {
                        close()
                        model.onSeriesRule.invoke(one.id)
                    }
                }
                PanelButton("Channel", icon = Icons.Outlined.CalendarMonth, focusRequester = entry.takeIf { !live && one == null }) {
                    close()
                    model.onOpenChannel(pick.channel.id)
                }
            }
        }
    }
}

/** Recording and following act on one show in the run, never on all of it. */
@Composable
private fun RunShow(show: GuideShow, model: GuideModel, ended: Boolean) {
    val colors = KobappTheme.colors
    val recording = model.recordings.isSet(show)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().focusKeyGroup("run.${show.id}"),
    ) {
        val fade = if (ended) 0.5f else 1f
        Text(show.start.localHhMm(), style = KobappTheme.type.bodySm, color = colors.textLo.copy(alpha = fade), modifier = Modifier.width(44.dp))
        Text(show.title, style = KobappTheme.type.bodySm, color = colors.textMd.copy(alpha = fade), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (show.recordable && !ended) {
            PanelIcon(
                icon = if (recording) Icons.Outlined.Close else Icons.Filled.FiberManualRecord,
                label = "${if (recording) "Cancel recording" else "Record"} ${show.title}",
                tint = if (recording) colors.textMd else colors.err,
                focusKey = "record",
            ) { model.recordings.toggle(show) }
        }
        FollowStar(show.title, LiveFollow.Title, model.follows)
    }
}

@Composable
private fun FollowButton(show: GuideShow, follows: Follows) {
    val followed = follows.isFollowed(show.matchTitle)
    PanelButton(
        if (followed) "Following" else "Follow",
        icon = if (followed) Icons.Filled.Star else Icons.Outlined.StarBorder,
        tint = KobappTheme.colors.action.takeIf { followed },
    ) { follows.toggle(show.title, LiveFollow.Title) }
}

@Composable
internal fun FollowStar(term: String, match: String, follows: Follows, tint: Color = KobappTheme.colors.textLo) {
    val followed = follows.isFollowed(remember(term) { ProgrammeTitle(term) })
    PanelIcon(
        icon = if (followed) Icons.Filled.Star else Icons.Outlined.StarBorder,
        label = "${if (followed) "Unfollow" else "Follow"} $term",
        tint = if (followed) KobappTheme.colors.action else tint,
        focusKey = "follow.$term",
    ) { follows.toggle(term, match) }
}
