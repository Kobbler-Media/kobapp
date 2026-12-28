package dev.kobbler.kobplayer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.concurrent.Volatile

/** What a player makes of a disc that plays with its own menus, whichever engine runs them. */
internal class DiscPlayback(private val lengthMs: StateFlow<Long>) {

    private val _menu = MutableStateFlow(DiscMenu.None)
    val menu: StateFlow<DiscMenu> = _menu.asStateFlow()

    private val _topMenu = MutableStateFlow(false)
    val topMenu: StateFlow<Boolean> = _topMenu.asStateFlow()

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    /** The loaded title is a disc with its menus. Its stills stand, its loops jump back and it starts where it likes. */
    @Volatile var runsMenus = false
        private set

    /** A menu is up, or what plays has no length: nothing to seek in or to buffer. */
    val idles: Boolean get() = runsMenus && (_menu.value == DiscMenu.Showing || lengthMs.value == 0L)

    fun load(source: MediaSource.Url?) {
        runsMenus = source?.disc == DiscStart.Menus
        showMenu(false)
        allowTopMenu(false)
        pause(false)
    }

    fun pause(byItself: Boolean) {
        _paused.value = runsMenus && byItself
    }

    fun allowTopMenu(allowed: Boolean) {
        _topMenu.value = runsMenus && allowed
    }

    fun showMenu(showing: Boolean) {
        _menu.value = when {
            !runsMenus -> DiscMenu.None
            showing -> DiscMenu.Showing
            else -> DiscMenu.Hidden
        }
    }

    /** [reportedMs], unless a disc's clock has nothing to say. */
    fun position(reportedMs: Long): Long? = if (runsMenus) discTimeMs(reportedMs, lengthMs.value) else reportedMs

    /** Where a title starts or picks up again: a disc only knows its beginning. */
    fun startMs(wantedMs: Long?): Long? = wantedMs.takeUnless { runsMenus }

    fun isFault(glitch: PlaybackGlitch): Boolean = !runsMenus || glitch.kind == PlaybackGlitch.Kind.PlayIgnored
}
