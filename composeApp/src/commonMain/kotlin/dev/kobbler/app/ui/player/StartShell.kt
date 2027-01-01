package dev.kobbler.app.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonSize
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.height
import dev.kobbler.kobfocus.focusInert
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import dev.kobbler.kobplayer.ui.TITLE_BRANDING_TAG
import dev.kobbler.kobplayer.ui.TitleBranding
import kotlinx.coroutines.delay

private val LiveTypes = setOf("livetv", "iptv")

/** A slow start: [fraction] is how full the player's buffer is, null while nothing has reached it. */
internal data class StartStatus(val fraction: Float?, val note: String? = null)

/** What to say of an opening title once its start is slow: [buffered] is the player's cache fill. */
internal fun GlobalPlayerState.startStatus(buffered: Float): StartStatus? {
    if (discLoading) return StartStatus(fraction = null, DISC_LOADING_NOTE)
    if (!isStarting || isPreparing || mediaType in LiveTypes) return null
    val wait = startWait ?: return null
    val fraction = buffered.takeIf { it > 0f }
    return StartStatus(fraction, STILL_CONNECTING_NOTE.takeIf { wait == StartWait.Stuck && fraction == null })
}

/** On its way to playing, with nothing for the controls to act on yet. */
internal val GlobalPlayerState.opening: Boolean get() = isPreparing || isStarting || discLoading

/** A passing word over playback that does not interrupt it. */
@Composable
internal fun PlayerNote(state: GlobalPlayerState, modifier: Modifier = Modifier) {
    val note = state.playerNote ?: return
    if (state.isStarting || state.isPreparing) return
    Text(
        text = note,
        style = KobappTheme.type.bodySm,
        color = KobappTheme.colors.textMd,
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(KobappTheme.colors.bg.copy(alpha = 0.7f))
            .padding(horizontal = KobappTheme.dimens.s4, vertical = KobappTheme.dimens.s2),
    )
}

/** The whole player while a stream is still being found and nothing has been loaded. */
@Composable
internal fun PendingStart(state: GlobalPlayerState, offerButtons: Boolean, onChooseStream: () -> Unit) = StartScreen(
    state, buffered = 0f, inert = false, offerButtons,
    onCancel = { state.onPreparingCancel?.invoke() ?: state.cancelPreparing() },
    onChooseStream = onChooseStream,
)

/** The film's art with its name in the corner, from the press of Play to the first picture. */
@Composable
internal fun StartScreen(state: GlobalPlayerState, buffered: Float, inert: Boolean, offerButtons: Boolean, onCancel: () -> Unit, onChooseStream: () -> Unit) {
    val colors = KobappTheme.colors
    Box(
        Modifier
            .fillMaxSize()
            .focusKeyGroup("prepare")
            .focusInert(inert)
            // Only being there keeps presses from what is under it. Consuming them would also cancel one on its own buttons.
            .then(if (inert) Modifier else Modifier.pointerInput(Unit) { })
            .background(if (state.mediaType in LiveTypes) colors.bg.copy(alpha = 0.85f) else colors.bg),
    ) {
        if (state.mediaType !in LiveTypes) StartArt(state)
        PlayerCorner(Modifier.testTag(TITLE_BRANDING_TAG)) {
            TitleBranding(
                logoUrl = state.logoUrl,
                title = state.title.takeIf { it.isNotBlank() } ?: "Connecting…",
                alignment = Alignment.BottomStart,
                color = colors.textHi,
            )
            state.subtitle?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(KobappTheme.dimens.s2))
                Text(it, style = KobappTheme.type.body, color = colors.textHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.fillMaxWidth().heightIn(min = StatusRoom), contentAlignment = Alignment.BottomStart) { StartNotes(state, buffered) }
            StartButtons(state, offerButtons && state.opening, onCancel, onChooseStream)
        }
    }
}

/** Held whether or not there is anything to say, so the name stays put when a word comes or goes. */
private val StatusRoom = 64.dp

@Composable
private fun StartNotes(state: GlobalPlayerState, buffered: Float) {
    val colors = KobappTheme.colors
    val caching = state.cachingProgress
    val status = state.startStatus(buffered)
    val percent = caching?.let { (it * 100).toInt() }
    val line = when {
        percent != null && percent > 0 -> "Getting this stream ready, $percent%"
        percent != null -> state.cachingNote ?: "Getting this stream ready"
        state.recoveryNotice -> state.preparingNote
        else -> status?.note
    }
    val fraction = if (caching != null) caching.takeIf { it > 0f } else status?.fraction
    Column(Modifier.padding(vertical = KobappTheme.dimens.s4), verticalArrangement = Arrangement.spacedBy(KobappTheme.dimens.s2)) {
        if (line != null) Text(line, style = KobappTheme.type.bodySm, color = colors.textHi)
        if (caching == null && status == null) return@Column
        val bar = Modifier.width(220.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
        val track = colors.textHi.copy(alpha = 0.28f)
        // An indeterminate bar while nothing has moved: a determinate one stuck at 0% reads as frozen.
        if (fraction == null) {
            LinearProgressIndicator(color = colors.action, trackColor = track, gapSize = 0.dp, modifier = bar)
        } else {
            // The engines report the cache in jumps; easing between them reads as filling, not ticking.
            val shown by animateFloatAsState(fraction, tween(durationMillis = 400))
            LinearProgressIndicator(progress = { shown }, color = colors.action, trackColor = track, gapSize = 0.dp, drawStopIndicator = {}, modifier = bar)
        }
    }
}

internal const val CHOOSE_STREAM = "Choose another stream"
private const val BUTTONS_AFTER_MS = 600L

/**
 * A start too quick to press anything in does not flash its buttons by. One clock for the whole of a start:
 * the search hands over to the player part way, and the buttons must not go while a remote stands on them.
 */
@Composable
internal fun rememberStartButtonsDue(state: GlobalPlayerState): Boolean {
    var due by remember { mutableStateOf(false) }
    LaunchedEffect(state.opening) {
        due = false
        if (!state.opening) return@LaunchedEffect
        delay(BUTTONS_AFTER_MS)
        due = true
    }
    return due
}

@Composable
private fun StartButtons(state: GlobalPlayerState, offered: Boolean, onCancel: () -> Unit, onChooseStream: () -> Unit) {
    FlowRow(
        Modifier.heightIn(min = KobButtonSize.Default.height),
        horizontalArrangement = Arrangement.spacedBy(KobappTheme.dimens.s3),
        verticalArrangement = Arrangement.spacedBy(KobappTheme.dimens.s2),
    ) {
        if (!offered) return@FlowRow
        if (state.canChooseStream) {
            KobButton(CHOOSE_STREAM, onChooseStream, icon = Lucide.ListVideo, modifier = Modifier.focusKey("chooseStream", preferredEntry = true))
        }
        KobButton("Cancel", onCancel, modifier = Modifier.focusKey("cancel", preferredEntry = !state.canChooseStream))
    }
}
