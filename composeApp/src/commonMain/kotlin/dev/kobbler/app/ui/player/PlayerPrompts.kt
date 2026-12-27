package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.SkipSegment
import dev.kobbler.app.data.shouldAutoSkipAd
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.dashboard.livetv.minutesLabel
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobplayer.ui.KeyHint
import dev.kobbler.kobplayer.ui.PillButton
import dev.kobbler.kobplayer.ui.PlayerChrome
import dev.kobbler.kobplayer.ui.PlayerControlsState
import dev.kobbler.kobplayer.ui.rowSize
import kotlinx.coroutines.delay

internal const val PromptFadesAfterMs = 10_000L
internal const val NextEpisodeCountdown = 10
private const val JumpNoteMs = 8_000L

/** A jump the player made by itself, and the way back from it. */
internal class AutoSkipped(val key: String, val length: String, val fromMs: Long)

/**
 * The one thing offered in the corner. It fades after a while and comes back with the controls; a
 * faded one is gone from the screen, so it cannot take a press.
 */
@Stable
internal class PromptState(private val controls: PlayerControlsState) {
    var offer by mutableStateOf<Offer?>(null)
        private set
    var faded by mutableStateOf(false)
        internal set
    var countdown by mutableStateOf<Int?>(null)
        internal set
    /** The viewer reached for the controls during this offer, so nothing happens by itself any more. */
    internal var held by mutableStateOf(false)
    var skipped by mutableStateOf<AutoSkipped?>(null)
        internal set
    private var dismissed by mutableStateOf<String?>(null)

    val showing: Offer? get() = offer?.takeIf { it.id != dismissed && (!faded || controls.visible) }

    internal fun offering(next: Offer?) {
        if (next?.id != offer?.id) {
            faded = false
            held = false
            countdown = null
            dismissed = null
        }
        offer = next
    }

    fun hold() {
        held = true
        countdown = null
    }

    fun dismiss() {
        dismissed = offer?.id
        countdown = null
    }

    /** Ad breaks the viewer asked to see after all, which are not skipped a second time. */
    internal val wanted = mutableSetOf<String>()

    fun goBack(seekTo: (Long) -> Unit) {
        val note = skipped ?: return
        skipped = null
        wanted += note.key
        seekTo(note.fromMs)
    }
}

/** Auto is the only mode that moves playback on its own, and it is never the client's default. */
@Composable
internal fun AutoSkipAds(state: GlobalPlayerState, part: SkipSegment?, prompt: PromptState, onSkip: (SkipSegment) -> Unit) {
    LaunchedEffect(part, state.adPosture, state.adSkipDisabled) {
        if (part?.segmentType != "ad_break" || part.key in prompt.wanted) return@LaunchedEffect
        if (!shouldAutoSkipAd(state.adPosture, state.adSkipDisabled)) return@LaunchedEffect
        prompt.skipped = AutoSkipped(part.key, minutesLabel((part.endSeconds - part.startSeconds).toLong()), part.startMs)
        onSkip(part)
    }
}

@Composable
internal fun rememberPromptState(offer: Offer?, controls: PlayerControlsState, isPlaying: Boolean, onNext: () -> Unit): PromptState {
    val prompt = remember(controls) { PromptState(controls) }
    SideEffect { prompt.offering(offer) }
    val next by rememberUpdatedState(onNext)
    LaunchedEffect(controls.visible, prompt.offer?.id) {
        if (controls.visible) {
            prompt.faded = false
            prompt.hold()
        } else if (prompt.offer is Offer.Skip) {
            delay(PromptFadesAfterMs)
            prompt.faded = true
        }
    }
    val counts = prompt.showing is Offer.Next && !controls.visible && !prompt.held && (isPlaying || (prompt.offer as? Offer.Next)?.atEnd == true)
    LaunchedEffect(counts, prompt.offer?.id) {
        if (!counts) return@LaunchedEffect
        for (left in (prompt.countdown ?: NextEpisodeCountdown) downTo 1) {
            prompt.countdown = left
            delay(1_000)
        }
        prompt.countdown = null
        prompt.dismiss()
        next()
    }
    LaunchedEffect(prompt.skipped) {
        if (prompt.skipped != null) {
            delay(JumpNoteMs)
            prompt.skipped = null
        }
    }
    return prompt
}

/** A skip, as a button that says how much of it there is and which key takes it. */
@Composable
internal fun SkipPrompt(offer: Offer.Skip, focus: Modifier, chrome: PlayerChrome, onTake: () -> Unit) {
    val colors = playerColors()
    PillButton(
        offer.label, onTake, colors, promptSize(chrome), focus.focusKey("ctrl.skip"), Icons.Outlined.SkipNext,
        fill = colors.raised, after = listOfNotNull(offer.length, "S".takeIf { chrome == PlayerChrome.Pointer }).joinToString("  ").ifEmpty { null }, described = false,
    )
}

@Composable
private fun promptSize(chrome: PlayerChrome) = rowSize(if (chrome == PlayerChrome.Tv) PlayerChrome.Pointer else chrome)

/** Beside the title while the controls are up, where there is no room for the card. */
@Composable
internal fun NextPill(focus: Modifier, chrome: PlayerChrome, onTake: () -> Unit) {
    val colors = playerColors()
    PillButton("Next episode", onTake, colors, promptSize(chrome), focus.focusKey("ctrl.next.now"), Icons.Outlined.SkipNext, fill = colors.raised, described = false)
}

@Composable
internal fun AutoSkipNote(skipped: AutoSkipped, chrome: PlayerChrome, onBack: () -> Unit) {
    val colors = playerColors()
    Row(
        Modifier.background(colors.raised, RoundedCornerShape(50)).padding(start = 18.dp, end = if (chrome == PlayerChrome.Tv) 18.dp else 4.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Skipped ${skipped.length} of ads", style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = colors.primary)
        if (chrome == PlayerChrome.Tv) KeyHint("Left", "Go back", colors)
        else PillButton("Go back", onBack, colors, rowSize(PlayerChrome.Pointer), described = false)
    }
}

/** The shape every question in the corner takes: a picture, what it is about, and two answers. [onChoosing] is an arrow pressed on them. */
@Composable
internal fun PromptCard(
    kicker: String,
    title: String,
    detail: String?,
    chrome: PlayerChrome,
    modifier: Modifier = Modifier,
    onChoosing: () -> Unit = {},
    picture: (@Composable () -> Unit)? = null,
    answers: @Composable RowScope.() -> Unit,
) {
    val colors = playerColors()
    Column(modifier.width(if (chrome == PlayerChrome.Touch) 344.dp else 372.dp).background(colors.menuBackground, RoundedCornerShape(16.dp)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (picture != null) Box(Modifier.width(132.dp).aspectRatio(16f / 9).clip(RoundedCornerShape(8.dp)).background(colors.raised), contentAlignment = Alignment.Center) { picture() }
            Column(Modifier.weight(1f)) {
                Text(kicker, style = KobappTheme.type.caption, color = colors.primaryDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(title, style = KobappTheme.type.body.copy(fontWeight = FontWeight.SemiBold), color = colors.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (detail != null) Text(detail, style = KobappTheme.type.caption, color = colors.primaryDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp).answerKeys(onChoosing), horizontalArrangement = Arrangement.spacedBy(8.dp), content = answers)
    }
}

/** Left and Right belong to the answers: past the card they are the picture's, and seek. */
@Composable
private fun Modifier.answerKeys(onChoosing: () -> Unit): Modifier {
    val focus = LocalFocusManager.current
    return onKeyEvent { event ->
        val direction = when (event.key) {
            Key.DirectionLeft -> FocusDirection.Left
            Key.DirectionRight -> FocusDirection.Right
            else -> return@onKeyEvent false
        }
        if (event.type == KeyEventType.KeyDown) {
            onChoosing()
            focus.moveFocus(direction)
        }
        true
    }.focusProperties {
        onExit = { if (requestedFocusDirection == FocusDirection.Left || requestedFocusDirection == FocusDirection.Right) cancelFocusChange() }
    }.focusGroup()
}

@Composable
internal fun RowScope.PromptAnswer(text: String, main: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, widest: String? = null) {
    val colors = playerColors()
    PillButton(
        text, onClick, colors, rowSize(PlayerChrome.Touch), modifier,
        fill = if (main) colors.accent else colors.raised, described = false, tint = null, widestWord = widest,
    )
}

@Composable
internal fun NextEpisodeCard(episode: Episode?, code: String?, countdown: Int?, atEnd: Boolean, focus: Modifier, chrome: PlayerChrome, onPlay: () -> Unit, onStay: () -> Unit, onChoosing: () -> Unit) {
    PromptCard(
        kicker = "Next episode",
        title = episode?.title ?: "Next episode",
        detail = listOfNotNull(code, episode?.duration).joinToString(" · ").ifEmpty { null },
        chrome = chrome,
        onChoosing = onChoosing,
        picture = episode?.thumbnailUrl?.let { url -> { AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) } },
    ) {
        PromptAnswer(if (countdown != null) "Play now  $countdown" else "Play now", main = true, onPlay, focus.focusKey("ctrl.next.now"), widest = countdown?.let { "Play now  00" })
        PromptAnswer(if (atEnd) "Stay here" else "Watch credits", main = false, onStay, Modifier.focusKey("ctrl.next.stay"))
    }
}
