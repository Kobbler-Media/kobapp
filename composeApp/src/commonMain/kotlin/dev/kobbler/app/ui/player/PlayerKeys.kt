package dev.kobbler.app.ui.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import dev.kobbler.kobplayer.DiscKey
import dev.kobbler.kobplayer.ui.PlayerControlsState
import dev.kobbler.kobplayer.ui.PlayerMenu

/** What the keys of a keyboard or a remote can ask of the player, wherever focus is in it. */
internal class PlayerShortcuts(
    val live: Boolean,
    val onStepRow: (Int) -> Unit = {},
    val onStepNumber: (Int) -> Unit = {},
    val onLastChannel: (() -> Unit)? = null,
    val onDigit: ((Char) -> Unit)? = null,
    val onChannels: (() -> Unit)? = null,
    val onEpisodes: (() -> Unit)? = null,
    val onRecord: (() -> Unit)? = null,
    val onNext: (() -> Unit)? = null,
    val onPrevious: (() -> Unit)? = null,
    val onTakePrompt: (() -> Boolean) = { false },
    val onMute: () -> Unit = {},
    val onFullscreen: (() -> Unit)? = null,
    val onPlayPause: () -> Unit = {},
    val onStepBy: (Long) -> Unit = {},
    val onDiscMenu: ((DiscKey) -> Unit)? = null,
)

/** The keys that mean the same whatever has focus. Arrows and OK belong to what is under them. */
internal fun PlayerShortcuts.handle(event: KeyEvent, controls: PlayerControlsState): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    if (event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return false
    fun run(action: (() -> Unit)?): Boolean {
        action?.invoke() ?: return false
        return true
    }
    val digit = DigitKeys[event.key]
    return when {
        digit != null -> run(onDigit?.let { { it(digit) } })
        live && event.key == Key.ChannelUp -> run { onStepNumber(1) }
        live && event.key == Key.ChannelDown -> run { onStepNumber(-1) }
        live && event.key == Key.PageUp -> run { onStepRow(-1) }
        live && event.key == Key.PageDown -> run { onStepRow(1) }
        live && (event.key == Key.LastChannel || event.key == Key.Backspace) -> run(onLastChannel)
        event.key == Key.Captions || event.key == Key.C -> run { controls.toggle(PlayerMenu.Sound) }
        event.key == Key.MediaNext || (event.isShiftPressed && event.key == Key.N) -> run(onNext)
        event.key == Key.MediaPrevious || (event.isShiftPressed && event.key == Key.P) -> run(onPrevious)
        event.key == Key.S -> onTakePrompt()
        event.key == Key.G -> run(onChannels)
        event.key == Key.E -> run(onEpisodes)
        event.key == Key.R -> run(onRecord)
        event.key == Key.M -> run(onMute)
        event.key == Key.F -> run(onFullscreen)
        event.key == Key.Menu || event.key == Key.D -> run(onDiscMenu?.let { { it(DiscKey.PopupMenu) } })
        event.key == Key.MediaTopMenu || event.key == Key.T -> run(onDiscMenu?.let { { it(DiscKey.TopMenu) } })
        event.key == Key.K -> run(onPlayPause)
        event.key == Key.J -> run { onStepBy(-VIDEO_SKIP_MS) }
        event.key == Key.L -> run { onStepBy(VIDEO_SKIP_MS) }
        else -> false
    }
}

private val DigitKeys: Map<Key, Char> = buildMap {
    listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine).forEachIndexed { i, key -> put(key, '0' + i) }
    listOf(Key.NumPad0, Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4, Key.NumPad5, Key.NumPad6, Key.NumPad7, Key.NumPad8, Key.NumPad9).forEachIndexed { i, key -> put(key, '0' + i) }
}

/** The channel card's own keys, while it is up; before that, Up and Down on a clear picture open it. */
internal fun ChannelDial.handle(event: KeyEvent, controls: PlayerControlsState, currentId: String?, onChannels: () -> Unit): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val step = when (event.key) {
        Key.DirectionUp -> -1
        Key.DirectionDown -> 1
        else -> 0
    }
    if (!open) {
        if (step == 0 || controls.visible) return false
        step(currentId, step)
        return true
    }
    when {
        step != 0 -> step(currentId, step)
        event.key == Key.Enter || event.key == Key.DirectionCenter || event.key == Key.NumPadEnter -> take()
        event.key == Key.Back || event.key == Key.Escape -> close()
        event.key == Key.DirectionLeft -> { close(); controls.show() }
        event.key == Key.DirectionRight -> { close(); onChannels() }
        else -> return false
    }
    return true
}
