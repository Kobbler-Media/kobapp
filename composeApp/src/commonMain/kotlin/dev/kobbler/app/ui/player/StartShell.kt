package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.BiasAlignment
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.FadeInImage
import dev.kobbler.app.ui.components.softenedArt
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import dev.kobbler.kobfocus.focusInert
import dev.kobbler.kobplayer.ui.StartStatus
import dev.kobbler.kobplayer.ui.TitleBranding

private val LiveTypes = setOf("livetv", "iptv")

/** The ring under an opening title's logo, once a start is slow: [buffered] is the player's cache fill. */
internal fun GlobalPlayerState.startStatus(buffered: Float): StartStatus? {
    if (discLoading) return StartStatus(fraction = null, DISC_LOADING_NOTE)
    if (!isStarting || isPreparing || mediaType in LiveTypes) return null
    val wait = startWait ?: return null
    val fraction = buffered.takeIf { it > 0f }
    return StartStatus(fraction, STILL_CONNECTING_NOTE.takeIf { wait == StartWait.Stuck && fraction == null })
}

/** The film's own art, for a start that takes long enough to look at. */
@Composable
internal fun StartArt(state: GlobalPlayerState) {
    val art = state.backdropUrl ?: softenedArt(state.posterUrl ?: return)
    FadeInImage(art, contentDescription = null, modifier = Modifier.fillMaxSize(), alpha = 0.4f)
}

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
internal fun PendingStart(state: GlobalPlayerState, accent: Color, onChooseStream: () -> Unit) {
    Box(Modifier.fillMaxSize().background(KobappTheme.colors.bg)) {
        PreparingShell(state, accent, inert = false, onCancel = { state.onPreparingCancel?.invoke() ?: state.cancelPreparing() }, onChooseStream = onChooseStream)
    }
}

@Composable
internal fun PreparingShell(
    state: GlobalPlayerState,
    accent: Color,
    inert: Boolean,
    onCancel: () -> Unit,
    onChooseStream: () -> Unit,
) {
    val colors = KobappTheme.colors
    val dimens = KobappTheme.dimens
    // Finding a stream takes seconds and back already calls it off; caching can take
    // minutes and is where cancelling or picking another release is a real choice.
    val searching = state.isStreamStart && !state.recoveryNotice && state.cachingProgress == null &&
        state.mediaType !in LiveTypes
    Box(
        Modifier
            .fillMaxSize()
            .focusKeyGroup("prepare")
            .focusInert(inert)
            .background(colors.bg.copy(alpha = 0.85f)),
        contentAlignment = Alignment.Center,
    ) {
        if (state.mediaType !in LiveTypes) {
            StartArt(state)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.5f to colors.bg.copy(alpha = 0.55f), 1f to colors.bg.copy(alpha = 0.8f))))
        }
        val resolvingLibraryFile = !state.isStreamStart && !state.recoveryNotice && state.cachingProgress == null
        TitleBranding(
            logoUrl = state.logoUrl,
            title = state.title.takeIf { it.isNotBlank() } ?: "Connecting…",
            status = state.startStatus(buffered = 0f),
            color = colors.textHi,
            noteColor = colors.textMd,
            modifier = Modifier.widthIn(max = 420.dp).padding(horizontal = dimens.s5),
        ) {
            if (searching || resolvingLibraryFile) return@TitleBranding
            Spacer(Modifier.height(dimens.s5))
            val progress = state.cachingProgress
            if (progress != null) CachingStatus(state, progress, accent) else FindingStatus(state)
            Spacer(Modifier.height(dimens.s5))
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.s3)) {
                KobButton(
                    text = "Cancel",
                    onClick = onCancel,
                    style = KobButtonStyle.Ghost,
                    modifier = Modifier.focusKey("cancel"),
                )
                if (progress != null && state.canChooseStream) {
                    KobButton(
                        text = CHOOSE_STREAM,
                        onClick = onChooseStream,
                        style = KobButtonStyle.Ghost,
                        modifier = Modifier.focusKey("chooseRelease"),
                    )
                }
            }
        }
        if (rememberStreamChoice(state.cachingProgress == null && state.canChooseStream)) ChooseStreamButton(onChooseStream)
    }
}

internal const val CHOOSE_STREAM = "Choose another stream"
private const val CHOOSE_STREAM_AFTER_MS = 600L

/** True once a start has gone on long enough that the button would not just flash by. */
@Composable
internal fun rememberStreamChoice(waiting: Boolean): Boolean {
    var due by remember(waiting) { mutableStateOf(false) }
    LaunchedEffect(waiting) {
        if (!waiting) return@LaunchedEffect
        delay(CHOOSE_STREAM_AFTER_MS)
        due = true
    }
    return waiting && due
}

@Composable
internal fun BoxScope.ChooseStreamButton(onClick: () -> Unit) {
    KobButton(
        text = CHOOSE_STREAM,
        onClick = onClick,
        style = KobButtonStyle.Ghost,
        modifier = Modifier.align(BiasAlignment(0f, 0.6f)).focusKey("chooseStream", preferredEntry = true),
    )
}

@Composable
private fun FindingStatus(state: GlobalPlayerState) {
    val colors = KobappTheme.colors
    val type = KobappTheme.type
    val dimens = KobappTheme.dimens
    state.subtitle?.takeIf { it.isNotBlank() }?.let {
        Text(it, style = type.bodySm, color = colors.textMd)
    }
    state.preparingNote?.let {
        Spacer(Modifier.height(dimens.s2))
        Text(it, style = type.bodySm, color = colors.textMd)
    }
}

@Composable
private fun CachingStatus(state: GlobalPlayerState, progress: Float, accent: Color) {
    val colors = KobappTheme.colors
    val type = KobappTheme.type
    val dimens = KobappTheme.dimens
    state.subtitle?.takeIf { it.isNotBlank() }?.let {
        Text(it, style = type.bodySm, color = colors.textMd)
        Spacer(Modifier.height(dimens.s2))
    }
    val percent = (progress * 100).toInt()
    Text(if (percent > 0) "Getting this stream ready, $percent%" else "Getting this stream ready", style = type.body, color = colors.textHi)
    state.cachingNote?.let {
        Spacer(Modifier.height(dimens.s1))
        Text(it, style = type.bodySm, color = colors.textMd)
    }
    Spacer(Modifier.height(dimens.s4))
    val bar = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp))
    // An indeterminate bar while nothing has moved: a determinate one stuck at 0% reads as frozen.
    if (progress > 0f) {
        LinearProgressIndicator(progress = { progress }, color = accent, trackColor = colors.elev2, modifier = bar)
    } else {
        LinearProgressIndicator(color = accent, trackColor = colors.elev2, modifier = bar)
    }
}
