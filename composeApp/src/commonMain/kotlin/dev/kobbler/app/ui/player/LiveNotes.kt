package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.LiveLeases
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.kobChromeInsets
import dev.kobbler.app.ui.dashboard.livetv.ChannelLabel
import dev.kobbler.app.ui.dashboard.livetv.rememberGuideClock
import dev.kobbler.app.ui.navigation.InterceptBack
import dev.kobbler.kobfocus.LocalFocusScope
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import dev.kobbler.kobplayer.ui.PillButton
import dev.kobbler.kobplayer.ui.rowSize
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull

private const val ArrivedMs = 4_000L

/** The way a channel change reads: the old picture stays, and the corner says what is coming. */
@Composable
internal fun BoxScope.LiveNotes(state: GlobalPlayerState, title: String, formFactor: FormFactor, controlsUp: Boolean) {
    val live = state.live
    val to = state.channelComing
    var arrived by remember { mutableStateOf(false) }
    var announced by remember { mutableIntStateOf(if (to == null) live.arrivals else live.arrivals - 1) }
    LaunchedEffect(live.arrivals, to == null) {
        if (to != null || live.arrivals == announced || formFactor != FormFactor.TV) return@LaunchedEffect
        announced = live.arrivals
        arrived = true
        delay(ArrivedMs)
        arrived = false
    }
    when {
        to != null -> CornerTitle("Changing to", to, to.titleAt(Clock.System.now()) ?: to.name, formFactor, running = true)
        arrived && !controlsUp -> live.channel?.let { CornerTitle(null, it, title, formFactor, running = false) }
        state.liveSeekingLabel != null -> CornerTitle(null, null, state.liveSeekingLabel.orEmpty(), formFactor, running = true)
    }
}

@Composable
private fun BoxScope.CornerTitle(lead: String?, channel: PlayerChannel?, title: String, formFactor: FormFactor, running: Boolean) {
    val colors = KobappTheme.colors
    val phone = formFactor == FormFactor.Phone
    Box(Modifier.matchParentSize().background(remember(colors) { Brush.verticalGradient(0.5f to colors.bg.copy(alpha = 0f), 1f to colors.bg.copy(alpha = 0.92f)) }))
    Column(
        Modifier.align(Alignment.BottomStart).windowInsetsPadding(kobChromeInsets).padding(horizontal = if (phone) 20.dp else 36.dp, vertical = if (phone) 18.dp else 27.dp).widthIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (channel != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (lead != null) Text(lead, style = KobappTheme.type.bodySm, color = colors.textMd)
            ChannelLabel(channel.name, channel.logoUrl, Modifier.widthIn(max = 160.dp).then(if (channel.logoUrl != null) Modifier.size(width = 56.dp, height = 28.dp) else Modifier))
        }
        Text(title, style = if (phone) KobappTheme.type.h3 else KobappTheme.type.h1, color = colors.textHi, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (running) LinearProgressIndicator(Modifier.width(270.dp).height(3.dp), color = colors.accLive, trackColor = colors.textHi.copy(alpha = 0.18f))
    }
}

/** No tuner is free. Any number of people can watch a channel one is already on, so those are the way out. */
@Composable
internal fun BoxScope.BusyTuners(busy: LiveLeases, column: ChannelColumn?, formFactor: FormFactor, onPick: (PlayerChannel) -> Unit, onDismiss: () -> Unit) {
    val colors = KobappTheme.colors
    val clock = rememberGuideClock(active = true)
    val phone = formFactor == FormFactor.Phone
    val on = remember(busy, column) { busy.items.mapNotNull { lease -> column?.channels?.firstOrNull { it.id == lease.channelId } }.distinctBy { it.id } }
    InterceptBack(enabled = true, onBack = onDismiss)
    val focus = LocalFocusScope.current
    LaunchedEffect(on) { if (!phone) focus.restore("busy.on.${on.firstOrNull()?.id}", maxFrames = 60) }
    Box(Modifier.matchParentSize().background(colors.bg.copy(alpha = 0.72f)).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss))
    Column(
        Modifier.align(Alignment.BottomStart).windowInsetsPadding(kobChromeInsets).padding(horizontal = if (phone) 20.dp else 36.dp, vertical = if (phone) 14.dp else 44.dp).focusKeyGroup("busy"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(if (busy.total == 1) "The tuner is busy" else "All ${busy.total} tuners are busy", style = if (phone) KobappTheme.type.h2 else KobappTheme.type.h1, color = colors.textHi)
        Text(if (on.isEmpty()) "Try again when one is free." else "These are already on, so you can join any of them.", style = KobappTheme.type.body, color = colors.textMd, modifier = Modifier.padding(bottom = 6.dp))
        for (pair in on.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            for (channel in pair) Box(Modifier.weight(1f)) {
                ChannelRow(
                    channel, channel.cellAt(clock.now), clock, "on.${channel.id}", current = false, formFactor = formFactor,
                    preferredEntry = channel.id == on.first().id, onFocused = {}, onClick = { onDismiss(); onPick(channel) },
                )
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
        PillButton(if (formFactor == FormFactor.TV) "Back" else "Stay here", onDismiss, playerColors(), rowSize(formFactor.playerChrome()), Modifier.padding(top = 8.dp).focusKey("back"), described = false)
    }
}
