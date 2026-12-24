package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.then
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LiveFollow
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.dashboard.livetv.ChannelLabel
import dev.kobbler.app.ui.dashboard.livetv.Follows
import dev.kobbler.app.ui.dashboard.livetv.GuideClock
import dev.kobbler.app.ui.dashboard.livetv.GuideDialog
import dev.kobbler.app.ui.dashboard.livetv.NoListings
import dev.kobbler.app.ui.dashboard.livetv.PanelActions
import dev.kobbler.app.ui.dashboard.livetv.PanelBody
import dev.kobbler.app.ui.dashboard.livetv.PanelButton
import dev.kobbler.app.ui.dashboard.livetv.PanelText
import dev.kobbler.app.ui.dashboard.livetv.PanelTitle
import dev.kobbler.app.ui.dashboard.livetv.localHhMm
import dev.kobbler.app.ui.dashboard.livetv.nowInstant
import dev.kobbler.app.ui.dashboard.livetv.timeUntil
import dev.kobbler.kobplayer.ui.KeyHint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What the list stands on, at the other side of the picture while the current channel plays on. */
@Composable
internal fun ChannelDetails(
    pick: () -> RailPick?,
    currentId: String?,
    follows: Follows,
    clock: GuideClock,
    formFactor: FormFactor,
    favs: Boolean,
    modifier: Modifier,
) {
    val stood = pick() ?: return
    val phone = formFactor == FormFactor.Phone
    val now = clock.now
    val cell = stood.cell
    val show = cell?.let { it.showAt(now) ?: it.shows.first() }
    val current = stood.channel.id == currentId && cell?.isOn(now) != false
    val next = cell?.let { on -> stood.channel.cells.firstOrNull { it.start >= on.end } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (phone) 2.dp else 4.dp)) {
        if (!phone && !current) cell?.imageUrl?.let {
            AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.padding(bottom = 8.dp).width(190.dp).aspectRatio(16f / 9).clip(RoundedCornerShape(10.dp)))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ChannelLabel(stood.channel.name, stood.channel.logoUrl, Modifier.widthIn(max = 90.dp).then(if (stood.channel.logoUrl != null) Modifier.size(64.dp, 32.dp) else Modifier), Alignment.CenterStart)
            cell?.let {
                val left = timeUntil(it.end, now)
                val note = if (!it.isOn(now)) "Starts in ${timeUntil(it.start, now)}" else if (current) "Watching, $left left" else "On now, $left left"
                Text(note, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textMd, maxLines = 1)
            }
        }
        Text(
            show?.title ?: NoListings,
            style = if (phone) KobappTheme.type.h3 else KobappTheme.type.h1, color = KobappTheme.colors.textHi,
            maxLines = if (phone) 1 else 2, overflow = TextOverflow.Ellipsis,
        )
        if (phone) return@Column
        show?.let {
            val facts = listOfNotNull("${it.start.localHhMm()} to ${it.end.localHhMm()}", it.episode).joinToString(" · ")
            Text(facts, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textMd, maxLines = 1, overflow = TextOverflow.Ellipsis)
            it.synopsis?.let { text -> Text(text, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textMd, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        next?.let { Text("Next ${it.start.localHhMm()} ${it.title}", style = KobappTheme.type.bodySm, color = KobappTheme.colors.textMd, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        if (formFactor == FormFactor.TV) {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val colors = playerColors()
                if (cell?.isOn(now) == false) KeyHint("OK", "Record", colors) else if (!current) KeyHint("OK", "Watch", colors)
                if (show != null && !favs) KeyHint("Hold OK", if (follows.isFollowed(show.matchTitle)) "Record or unfollow" else "Record or follow", colors)
                if (favs) KeyHint("Left", "Channels", colors) else KeyHint("Right", "Favs", colors)
            }
        }
    }
}

/** What can be done with the show a row stands on, short of watching it. */
@Composable
internal fun RailMenu(pick: RailPick, api: KobblerApi, follows: Follows, onDismiss: () -> Unit) {
    val now = nowInstant()
    val show = pick.cell?.let { it.showAt(now) ?: it.shows.first() }
    val scope = rememberCoroutineScope()
    var sent by remember { mutableStateOf<Boolean?>(null) }
    GuideDialog(onDismiss) {
        PanelBody {
            PanelTitle(show?.title ?: pick.channel.name)
            PanelText(if (show != null) "${pick.channel.name}, ${show.start.localHhMm()} to ${show.end.localHhMm()}" else NoListings)
            if (sent == false) PanelText("That couldn't be recorded.", KobappTheme.colors.err)
            if (show != null) PanelActions {
                if (show.recordable) PanelButton(
                    if (sent == true || show.recordingId != null) "Will record" else "Record", primary = true, enabled = sent != true && show.recordingId == null,
                    icon = Icons.Rounded.FiberManualRecord, tint = KobappTheme.colors.err,
                ) { scope.launch { sent = runCatching { api.recordLiveGuideEntry(show.id) }.isSuccess } }
                PanelButton(if (follows.isFollowed(show.matchTitle)) "Following" else "Follow", icon = Icons.Rounded.Star) { follows.toggle(show.title, LiveFollow.Title) }
            }
        }
    }
}
