package dev.kobbler.app.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.kobChromeInsets
import dev.kobbler.app.ui.dashboard.livetv.GuideClock
import dev.kobbler.app.ui.dashboard.livetv.rememberGuideClock
import dev.kobbler.kobfocus.focusInert
import dev.kobbler.kobplayer.ui.KeyHint
import kotlinx.coroutines.delay

internal const val DialWaitMs = 1_500L

/**
 * Up, Down and the number keys over a clear picture: the channel they land on is shown first, and
 * tuned once the viewer has stopped pressing. A tuner takes seconds, a card takes none.
 */
@Stable
internal class ChannelDial(private val onTune: (PlayerChannel) -> Unit) {
    var column by mutableStateOf<ChannelColumn?>(null)
        internal set
    var at by mutableStateOf<PlayerChannel?>(null)
        private set
    var digits by mutableStateOf("")
        private set
    /** Goes up with every press, which starts the wait again. */
    var presses by mutableIntStateOf(0)
        private set

    val open: Boolean get() = at != null || digits.isNotEmpty()

    fun step(currentId: String?, by: Int, numbers: Boolean = false) {
        val column = column ?: return
        val from = at?.id ?: currentId
        at = (if (numbers) column.nextNumber(from, by) else column.beside(from, by)) ?: return
        digits = ""
        presses++
    }

    fun type(key: Char) {
        digits = (digits + key).takeLast(6)
        at = column?.numbered(digits)
        presses++
    }

    fun close() {
        at = null
        digits = ""
    }

    fun take() {
        val channel = at
        close()
        channel?.let(onTune)
    }
}

@Composable
internal fun rememberChannelDial(onTune: (PlayerChannel) -> Unit): ChannelDial {
    val tune by rememberUpdatedState(onTune)
    val dial = remember { ChannelDial { tune(it) } }
    LaunchedEffect(dial.presses) {
        if (!dial.open) return@LaunchedEffect
        delay(DialWaitMs)
        dial.take()
    }
    return dial
}

@Composable
internal fun BoxScope.ChannelDialCard(dial: ChannelDial, currentId: String?, formFactor: FormFactor) {
    val clock = rememberGuideClock(active = true)
    val colors = KobappTheme.colors
    val phone = formFactor == FormFactor.Phone
    Box(Modifier.matchParentSize().background(remember(colors) { Brush.horizontalGradient(0.1f to colors.bg.copy(alpha = 0.92f), 0.62f to colors.bg.copy(alpha = 0f)) }))
    val at = dial.at
    if (at == null) {
        Text(
            "Channel ${dial.digits}", style = KobappTheme.type.h2, color = colors.textHi,
            modifier = Modifier.align(Alignment.CenterStart).windowInsetsPadding(kobChromeInsets).padding(start = 36.dp),
        )
        return
    }
    val column = dial.column
    Column(
        Modifier.align(Alignment.CenterStart).windowInsetsPadding(kobChromeInsets).padding(start = if (phone) 20.dp else 36.dp).width(if (phone) 400.dp else 450.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        column?.beside(at.id, -1)?.let { Beside(it, currentId, clock, formFactor) }
        // The picture keeps the remote: a card that took it would leave nothing focused when it goes.
        Box(Modifier.focusInert(true)) {
            ChannelRow(
                at, at.cellAt(clock.now), clock, "dial", current = at.id == currentId, formFactor = formFactor, preferredEntry = true,
                onFocused = {}, onClick = dial::take, height = 84.dp, chosen = true, next = at.cellAt(clock.now)?.let(at::nextAfter),
            )
        }
        Column(Modifier.padding(start = channelMarkWidth(formFactor)), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            WaitBar(dial.presses)
            Text(
                if (dial.digits.isEmpty()) "Changing channel when the bar runs out" else "Channel ${dial.digits}",
                style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = colors.textHi,
            )
        }
        column?.beside(at.id, 1)?.let { Beside(it, currentId, clock, formFactor) }
        if (phone) Text("Tap to watch now, or tap the picture to stay", style = KobappTheme.type.caption, color = colors.textMd, modifier = Modifier.padding(start = channelMarkWidth(formFactor)))
        else Row(Modifier.padding(start = channelMarkWidth(formFactor), top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val player = playerColors()
            val tv = formFactor == FormFactor.TV
            KeyHint(if (tv) "OK" else "Enter", "Watch now", player)
            KeyHint(if (tv) "Back" else "Esc", "Stay here", player)
            if (tv) KeyHint("Left", "Controls", player)
        }
    }
}

@Composable
private fun Beside(channel: PlayerChannel, currentId: String?, clock: GuideClock, formFactor: FormFactor) {
    Box(Modifier.graphicsLayer { alpha = 0.55f }.padding(end = 60.dp).focusInert(true)) {
        ChannelRow(
            channel, channel.cellAt(clock.now), clock, "dial.${channel.id}", current = channel.id == currentId, formFactor = formFactor, preferredEntry = false,
            onFocused = {}, onClick = {}, height = 56.dp,
        )
    }
}

/** Drawn, not composed, each frame: it runs for the whole of the wait. */
@Composable
private fun WaitBar(presses: Int) {
    val left = remember { Animatable(1f) }
    LaunchedEffect(presses) {
        left.snapTo(1f)
        left.animateTo(0f, tween(DialWaitMs.toInt(), easing = LinearEasing))
    }
    val track = KobappTheme.colors.textHi.copy(alpha = 0.18f)
    val fill = KobappTheme.colors.accLive
    Box(Modifier.fillMaxWidth().height(4.dp).drawBehind {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = round)
        drawRoundRect(fill, size = size.copy(width = size.width * left.value), cornerRadius = round)
    })
}
