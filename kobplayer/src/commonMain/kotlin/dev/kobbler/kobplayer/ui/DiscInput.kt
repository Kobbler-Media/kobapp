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
 *   A Java disc has no word for a menu: whatever it draws counts, a hint over the film too.
 * - Play/pause brings the controls up over a menu, as does "Player controls" beside the back arrow,
 *   which a tap or a mouse move shows. While they are up every key is theirs.
 * - Over the film every key is the player's, as for any title, and its row has "Pop-up menu" and
 *   "Top menu". A remote's Menu (D on a keyboard) and Top menu (T) reach the disc at any time.
 * - Back closes a pop-up menu over the film, and otherwise leaves the player.
 */
@Immutable
class DiscControls(
    val menu: DiscMenu,
    val hasLength: Boolean,
    val onKey: (DiscKey) -> Unit,
    val onPoint: (at: Offset, picture: IntSize, press: Boolean) -> Unit,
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
