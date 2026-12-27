package dev.kobbler.kobplayer.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.IntSize
import dev.kobbler.kobplayer.DiscKey
import dev.kobbler.kobplayer.DiscMenu

/**
 * Who has the keys, the mouse and the finger while a disc plays with its own menus. The same on
 * every platform:
 *
 * - The disc has the arrows, OK and the picture while a menu of its is up, and while it plays
 *   something without a length, where the player has nothing to seek. The controls go away for it.
 *   A finger has a remote on screen for them, which it can drag or put away.
 *   A Java disc has no word for a menu: whatever it draws counts, a hint over the film too.
 * - Play/pause brings the controls up over a menu, as does "Player controls" beside the back arrow,
 *   which a tap or a mouse move shows. While they are up every key is theirs. A pause from the
 *   disc's own menu leaves them away, as they would cover the way on.
 * - Over the film every key is the player's, as for any title, and its row has "Pop-up menu", and
 *   "Disc menu" where the disc lets its top menu be called. A remote's Menu (D on a keyboard) and Top menu (T) reach the disc at any time.
 * - A disc knows no Back, but its pop-up key closes a page as it closes a pop-up. Back is sent as
 *   that key once something was opened (OK, a tap or the pop-up key), or while a menu is up over the
 *   film. Never twice running: the next Back leaves, whatever the disc made of the first. With
 *   nothing opened Back leaves at once, as the arrow on screen always does. On a desktop Escape
 *   first takes the window out of full screen, as everywhere in the app.
 */
@Immutable
class DiscControls(
    val menu: DiscMenu,
    val hasLength: Boolean,
    val onKey: (DiscKey) -> Unit,
    val onPopup: () -> Unit,
    val onPoint: (at: Offset, picture: IntSize, press: Boolean) -> Unit,
    val paused: Boolean = false,
) {
    val hasInput: Boolean get() = menu == DiscMenu.Showing || !hasLength
}

internal fun discKey(key: Key): DiscKey? = when (key) {
    Key.DirectionUp -> DiscKey.Up
    Key.DirectionDown -> DiscKey.Down
    Key.DirectionLeft -> DiscKey.Left
    Key.DirectionRight -> DiscKey.Right
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> DiscKey.Select
    else -> null
}
