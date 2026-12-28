package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LiveFollowAiring
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.CenterFocusedItem
import dev.kobbler.app.ui.dashboard.iptv.iptvName
import dev.kobbler.app.ui.dashboard.livetv.ChannelLabel
import dev.kobbler.app.ui.dashboard.livetv.Follows
import dev.kobbler.app.ui.dashboard.livetv.GuideCell
import dev.kobbler.app.ui.dashboard.livetv.GuideClock
import dev.kobbler.app.ui.dashboard.livetv.GuideFav
import dev.kobbler.app.ui.dashboard.livetv.NoListings
import dev.kobbler.app.ui.dashboard.livetv.localHhMm
import dev.kobbler.app.ui.dashboard.livetv.pickFavs
import dev.kobbler.app.ui.dashboard.livetv.refreshFollowAirings
import dev.kobbler.app.ui.dashboard.livetv.rememberFollowAirings
import dev.kobbler.app.ui.dashboard.livetv.rememberFollows
import dev.kobbler.app.ui.dashboard.livetv.rememberGuideClock
import dev.kobbler.app.ui.dashboard.livetv.singleCell
import dev.kobbler.app.ui.dashboard.livetv.timeUntil
import dev.kobbler.app.ui.dashboard.livetv.toFav
import dev.kobbler.app.ui.player.audiobook.PanelTab
import dev.kobbler.kobfocus.LocalFocusScope
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

private enum class RailTab { Channels, Favs }

/** What the list is standing on, for the details at the other side of the picture. */
@Immutable
internal class RailPick(val channel: PlayerChannel, val cell: GuideCell?)

/**
 * The guide's "now" column over the player: same channels, same art, same order. OK switches on the
 * same surface, and nothing about playback is owned here.
 *
 * Right from the live edge opened it, and Right again goes on to Favs; Left goes back the same way.
 */
@Composable
fun LiveChannelRail(
    api: KobblerApi,
    currentChannelId: String?,
    accent: Color,
    formFactor: FormFactor,
    tunersInUse: Int,
    tunerCount: Int,
    modifier: Modifier = Modifier,
    iptv: Boolean = false,
    previous: PlayerChannel? = null,
    onPick: (PlayerChannel) -> Unit,
    onOpenGuide: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val column = rememberChannelColumn(api, iptv)
    val follows = rememberFollows(api)
    val clock = rememberGuideClock(active = true)
    var tab by remember { mutableStateOf(RailTab.Channels) }
    var stoodOn by remember { mutableStateOf<RailPick?>(null) }
    var held by remember { mutableStateOf<RailPick?>(null) }
    val phone = formFactor == FormFactor.Phone
    val scope = LocalFocusScope.current
    val focus = LocalFocusManager.current
    var onTabs by remember { mutableStateOf(false) }
    var onGuide by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = sidePanelWidth(formFactor, maxWidth)
        val screen = maxHeight
        val roomForDetails = maxWidth - width >= 260.dp
        if (roomForDetails && stoodOn != null) FootShade()
        SidePanel(
            "channelrail", formFactor, width, onDismiss,
            modifier.onPreviewKeyEvent { event ->
                if (phone || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> { if (onGuide) focus.moveFocus(FocusDirection.Left) else if (tab == RailTab.Favs) tab = RailTab.Channels else onDismiss(); true }
                    Key.DirectionRight -> { if (onTabs) focus.moveFocus(FocusDirection.Right) else if (tab == RailTab.Channels) tab = RailTab.Favs; true }
                    else -> false
                }
            },
            closeLabel = "Close channels",
        ) {
            Row(Modifier.fillMaxWidth().onFocusChanged { onTabs = it.hasFocus }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                PanelTab(if (iptv && !phone) "Your channels" else "Channels", tab == RailTab.Channels, "tab.channels", { tab = RailTab.Channels })
                PanelTab("Favs", tab == RailTab.Favs, "tab.favs", { tab = RailTab.Favs }, Icons.Rounded.Star)
                Spacer(Modifier.weight(1f))
                if (onOpenGuide != null && !phone) Box(Modifier.onFocusChanged { onGuide = it.hasFocus }) { PanelTab("Full guide", false, "guide", onOpenGuide) }
            }
            val tuners = "$tunersInUse of $tunerCount tuners in use".takeIf { tunerCount > 0 && !iptv }
            if (tuners != null || (phone && onOpenGuide != null)) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tuners.orEmpty(), style = KobappTheme.type.caption, color = KobappTheme.colors.textLo, modifier = Modifier.weight(1f).padding(4.dp))
                if (onOpenGuide != null && phone) PanelTab("Full guide", false, "guide", onOpenGuide)
            }
            val stand = { pick: RailPick -> stoodOn = pick }
            when {
                tab == RailTab.Favs -> FavsList(api, column, follows, iptv, previous, currentChannelId, clock, formFactor, onPick, stand)
                column == null -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accent, modifier = Modifier.size(28.dp))
                }
                column.channels.isEmpty() -> Text(
                    if (iptv) "Star channels on the IPTV page and they are listed here." else "No channels",
                    style = KobappTheme.type.bodySm, color = KobappTheme.colors.textLo, modifier = Modifier.padding(vertical = 24.dp),
                )
                else -> ChannelRows(column.channels, currentChannelId, clock, formFactor, screen, onPick, stand, onHold = { held = it })
            }
        }
        if (roomForDetails) {
            ChannelDetails(
                pick = { stoodOn }, currentId = currentChannelId, follows = follows, clock = clock, formFactor = formFactor, favs = tab == RailTab.Favs,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = if (phone) 20.dp else 36.dp, bottom = if (phone) 16.dp else 30.dp)
                    .width((maxWidth - width - if (phone) 24.dp else 48.dp).coerceAtMost(480.dp)),
            )
        }
    }
    LaunchedEffect(tab, column == null) {
        if (!phone && tab == RailTab.Channels && column?.channels?.any { it.id == currentChannelId } == true) scope.restore("channelrail.ch.$currentChannelId")
    }
    held?.let { RailMenu(it, api, follows) { held = null } }
}

@Composable
private fun ColumnScope.ChannelRows(
    channels: List<PlayerChannel>,
    currentId: String?,
    clock: GuideClock,
    formFactor: FormFactor,
    screen: Dp,
    onPick: (PlayerChannel) -> Unit,
    onStand: (RailPick) -> Unit,
    onHold: (RailPick) -> Unit,
) {
    val phone = formFactor == FormFactor.Phone
    val rowHeight = railRowHeight(formFactor)
    val gap = 5.dp
    val currentIndex = remember(channels, currentId) { channels.indexOfFirst { it.id == currentId }.takeIf { it >= 0 } }
    LaunchedEffect(currentIndex) { currentIndex?.let { onStand(RailPick(channels[it], channels[it].cellAt(clock.now))) } }
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        val state = rememberPanelListState(currentIndex, rowHeight, gap, maxHeight, channels, thumb = phone)
        var focused by remember { mutableIntStateOf(-1) }
        CenterFocusedItem(state, focused, topRow = 0)
        LazyColumn(
            state = state,
            verticalArrangement = Arrangement.spacedBy(gap, if (phone) Alignment.Bottom else Alignment.Top),
            contentPadding = PaddingValues(top = if (phone) thumbListTop(currentIndex, rowHeight, gap, maxHeight) else 8.dp, bottom = if (phone) 8.dp else screen * 0.42f),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(channels, key = { _, it -> it.id }) { index, channel ->
                val cell = channel.cellAt(clock.now)
                ChannelRow(
                    channel, cell, clock, "ch.${channel.id}", current = channel.id == currentId, formFactor = formFactor,
                    // Nothing is focused under a thumb, so there the ring says which one is playing.
                    chosen = phone && channel.id == currentId,
                    preferredEntry = index == (currentIndex ?: 0),
                    onFocused = { focused = index; onStand(RailPick(channel, cell)) },
                    onClick = { onPick(channel) },
                    onHold = { onHold(RailPick(channel, cell)) },
                )
            }
        }
    }
}

internal fun railRowHeight(formFactor: FormFactor): Dp = if (formFactor == FormFactor.Phone) 58.dp else if (formFactor == FormFactor.TV) 60.dp else 70.dp

@Composable
internal fun ChannelRow(
    channel: PlayerChannel,
    cell: GuideCell?,
    clock: GuideClock,
    focusKey: String,
    current: Boolean,
    formFactor: FormFactor,
    preferredEntry: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onHold: (() -> Unit)? = null,
    height: Dp = railRowHeight(formFactor),
    chosen: Boolean = false,
    next: GuideCell? = null,
) {
    PanelRow(
        focusKey, preferredEntry, current, cell?.tint, height, onFocused, onClick, onHold, empty = cell == null, chosen = chosen,
        lead = { ChannelMark(channel, formFactor) },
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            cell?.imageUrl?.let {
                AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxHeight().aspectRatio(if (formFactor == FormFactor.Phone) 1f else 16f / 9))
            }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(
                    cell?.let { it.showAt(clock.now)?.title ?: it.title } ?: NoListings,
                    style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold, lineHeight = 18.sp), color = if (cell == null) KobappTheme.colors.textLo else KobappTheme.colors.textHi,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                RowTiming(cell, clock, current)
                next?.let { RowNote("Next ${it.start.localHhMm()} ${it.title}") }
            }
        }
        cell?.takeIf { it.isOn(clock.now) }?.let { ElapsedStrip(it, clock, Modifier.align(Alignment.BottomStart)) }
    }
}

internal fun channelMarkWidth(formFactor: FormFactor): Dp = if (formFactor == FormFactor.Phone) 60.dp else 78.dp

@Composable
internal fun ChannelMark(channel: PlayerChannel, formFactor: FormFactor) {
    Column(Modifier.width(channelMarkWidth(formFactor)).padding(end = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ChannelLabel(channel.name, channel.logoUrl, Modifier.fillMaxWidth().then(if (channel.logoUrl != null) Modifier.height(34.dp) else Modifier), logo = Modifier.fillMaxSize())
        channel.number?.let { Text(it, style = KobappTheme.type.labelSm, color = KobappTheme.colors.textLo, maxLines = 1) }
    }
}

@Composable
private fun RowTiming(cell: GuideCell?, clock: GuideClock, current: Boolean) {
    val now = clock.now
    val timing = when {
        cell == null -> "Watch live".takeUnless { current }
        cell.isOn(now) -> "${timeUntil(cell.end, now)} left"
        else -> "${cell.start.localHhMm()}, in ${timeUntil(cell.start, now)}"
    }
    WatchingNote(current, timing)
}

/** The line under a title in a list, which says so in words when it is the one on. */
@Composable
internal fun WatchingNote(watching: Boolean, rest: String?) {
    val live = KobappTheme.colors.accLive
    RowNote(buildAnnotatedString {
        if (watching) withStyle(SpanStyle(color = live, fontWeight = FontWeight.SemiBold)) { append("Watching") }
        if (watching && rest != null) append(", ")
        rest?.let(::append)
    })
}

/** A channel beside words about it: its logo starts where they do. */
@Composable
internal fun ChannelBadge(channel: PlayerChannel, formFactor: FormFactor) {
    val logo = when (formFactor) { FormFactor.Phone -> DpSize(64.dp, 34.dp); FormFactor.TV -> DpSize(84.dp, 34.dp); FormFactor.Desktop -> DpSize(94.dp, 40.dp) }
    ChannelLabel(channel.name, channel.logoUrl, if (channel.logoUrl != null) Modifier.size(logo) else Modifier.widthIn(max = 160.dp), Alignment.CenterStart, Modifier.fillMaxSize())
}

@Composable
private fun RowNote(text: String) = RowNote(AnnotatedString(text))

@Composable
private fun RowNote(text: AnnotatedString) =
    Text(text, style = KobappTheme.type.caption, color = KobappTheme.colors.textMd, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun ElapsedStrip(cell: GuideCell, clock: GuideClock, modifier: Modifier) {
    val gone = ((clock.now - cell.start) / (cell.end - cell.start)).toFloat().coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(3.dp).background(KobappTheme.colors.textHi.copy(alpha = 0.18f))) {
        Box(Modifier.fillMaxWidth(gone).fillMaxHeight().background(KobappTheme.colors.accLive))
    }
}

/** The way back, then followed shows: what is on now, then what is soonest. */
@Composable
private fun ColumnScope.FavsList(
    api: KobblerApi,
    column: ChannelColumn?,
    follows: Follows,
    iptv: Boolean,
    previous: PlayerChannel?,
    currentId: String?,
    clock: GuideClock,
    formFactor: FormFactor,
    onPick: (PlayerChannel) -> Unit,
    onStand: (RailPick) -> Unit,
) {
    val airings = rememberFollowAirings(api)
    val recordings = rememberCoroutineScope()
    val now = clock.now
    val favs = remember(airings, now, iptv) {
        pickFavs(airings.orEmpty().filter { (it.source != LiveFollowAiring.Tuner) == iptv }.mapNotNull { it.toFav() }, emptyList(), now)
    }
    val phone = formFactor == FormFactor.Phone
    val focus = LocalFocusScope.current
    val nothing = previous == null && favs.isEmpty()
    LaunchedEffect(nothing) { if (!phone) focus.restore(if (nothing) "channelrail.tab.favs" else "channelrail.fav.0", maxFrames = 60) }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(5.dp, if (phone) Alignment.Bottom else Alignment.Top),
        contentPadding = PaddingValues(vertical = 8.dp),
        modifier = Modifier.fillMaxWidth().weight(1f),
    ) {
        if (previous != null) {
            item("last.label") { PanelLabel("Last channel") }
            item("last") {
                val channel = column?.channels?.firstOrNull { it.id == previous.id } ?: previous
                val cell = channel.cellAt(now)
                ChannelRow(channel, cell, clock, "fav.0", current = false, formFactor = formFactor, preferredEntry = true, onFocused = { onStand(RailPick(channel, cell)) }, onClick = { onPick(channel) })
            }
        }
        if (airings != null) item("shows.label") { PanelLabel(if (favs.isEmpty()) "Follow shows and teams in the guide to find them here." else "Your shows") }
        itemsIndexed(favs, key = { _, it -> it.key }) { index, fav ->
            val channel = column?.channels?.firstOrNull { it.id == fav.channelId } ?: fav.asChannel(iptv)
            val cell = singleCell(fav.show)
            ChannelRow(
                channel, cell, clock, "fav.${index + if (previous != null) 1 else 0}", current = channel.id == currentId && fav.show.isOn(now), formFactor = formFactor,
                preferredEntry = previous == null && index == 0,
                onFocused = { onStand(RailPick(channel, cell)) },
                onClick = {
                    if (fav.show.isOn(now)) onPick(channel)
                    else if (fav.show.recordable) recordings.launch { runCatching { api.recordLiveGuideEntry(fav.show.id) }.onSuccess { refreshFollowAirings() } }
                },
            )
        }
    }
}

private fun GuideFav.asChannel(iptv: Boolean) = PlayerChannel(
    channelId, if (iptv) iptvName(channelName) else channelName, null, channelLogo.takeUnless { iptv }, listOf(singleCell(show)),
    iptv = if (iptv) IptvChannel(channelId, channelName, channelLogo, null, null, null) else null,
)

@Composable
internal fun PanelLabel(text: String) =
    Text(text, style = KobappTheme.type.caption.copy(fontWeight = FontWeight.SemiBold), color = KobappTheme.colors.textLo, modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp))
