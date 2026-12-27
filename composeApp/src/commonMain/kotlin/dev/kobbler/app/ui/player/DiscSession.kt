package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.kobbler.kobplayer.DiscKey
import dev.kobbler.kobplayer.DiscMenu
import dev.kobbler.kobplayer.Player
import dev.kobbler.kobplayer.pointDiscAt
import dev.kobbler.kobplayer.ui.DiscControls
import dev.kobbler.kobplayer.ui.PlayerControlsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

// Android 16 sends one press twice, as a key and as a back gesture. The second must neither open
// the pop-up again nor, once it has closed, leave the player.
private const val OneBackPressMs = 1_000L

private const val DiscAnswersMs = 4_000L

/** A disc playing with its own menus, by the rules of [DiscControls]. */
@Stable
internal class DiscSession(
    private val player: Player,
    private val state: GlobalPlayerState,
    private val controls: PlayerControlsState,
    private val scope: CoroutineScope,
) {
    var menu by mutableStateOf(player.discMenu.value)
        private set
    private var topMenuAllowed by mutableStateOf(player.discTopMenu.value)
    private var paused by mutableStateOf(player.discPaused.value)

    /** Going to the disc's menu is worth a button: the disc allows it, and it is not up already. */
    val offersMenu: Boolean get() = topMenuAllowed && (menu != DiscMenu.Showing || state.discPlaysFilm)
    private var opened by mutableStateOf(false)
    private var closing by mutableStateOf(false)
    private var unanswered: Job? = null

    val takesBack: Boolean get() = closing || opened && menu == DiscMenu.Showing

    suspend fun follow(): Unit = coroutineScope {
        launch { player.discTopMenu.collect { topMenuAllowed = it } }
        launch { player.discPaused.collect { paused = it } }
        launch { player.durationMs.drop(1).collect { unanswered?.cancel() } }
        player.discMenu.collect {
            menu = it
            opened = it == DiscMenu.Showing && (opened || state.discPlaysFilm)
            if (it == DiscMenu.Showing) unanswered?.cancel()
        }
    }

    fun controls(hasLength: Boolean) = DiscControls(
        menu = menu, hasLength = hasLength, onKey = ::press, onPopup = { ask(DiscKey.PopupMenu) },
        onPoint = { at, picture, press ->
            if (press && menu == DiscMenu.Showing) opened = true
            player.pointDiscAt(at.x, at.y, picture.width, picture.height, crop = null, press)
        },
        paused = paused,
    )

    private fun press(key: DiscKey) {
        if (key == DiscKey.Select && menu == DiscMenu.Showing) opened = true
        player.sendDiscKey(key)
    }

    /** One of the disc's two menus, which it may have no use for just now and never says so. */
    fun ask(key: DiscKey) {
        controls.hide()
        if (key == DiscKey.TopMenu && !topMenuAllowed) return refused(key)
        opened = key == DiscKey.PopupMenu && menu != DiscMenu.Showing
        unanswered?.cancel()
        if (menu != DiscMenu.Showing) unanswered = scope.launch {
            delay(DiscAnswersMs)
            refused(key)
        }
        player.sendDiscKey(key)
    }

    private fun refused(key: DiscKey) {
        opened = false
        state.flashNote(if (key == DiscKey.TopMenu) "This disc doesn't open its menu here" else "This disc has no pop-up menu here")
    }

    fun back() {
        if (closing) return
        opened = false
        closing = true
        controls.hide()
        player.sendDiscKey(DiscKey.PopupMenu)
        scope.launch {
            delay(OneBackPressMs)
            closing = false
            if (menu == DiscMenu.Showing) state.flashNote("Press Back again to leave")
        }
    }
}

@Composable
internal fun rememberDiscSession(player: Player, state: GlobalPlayerState, controls: PlayerControlsState): DiscSession? {
    val scope = rememberCoroutineScope()
    val session = remember(player, state) { DiscSession(player, state, controls, scope) }
    LaunchedEffect(session) { session.follow() }
    return session.takeIf { it.menu != DiscMenu.None }
}
