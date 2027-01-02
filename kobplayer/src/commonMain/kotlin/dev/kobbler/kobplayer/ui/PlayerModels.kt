package dev.kobbler.kobplayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

data class PlayerColors(
    val primary: Color = Color.White,
    val primaryDim: Color = Color.White.copy(alpha = 0.7f),
    val primaryFaint: Color = Color.White.copy(alpha = 0.4f),
    val accent: Color = Color(0xFF8AB4F8),
    val alert: Color = Color(0xFFEA7460),
    val live: Color = Color(0xFFEE7D4F),
    val seekBarActive: Color = Color.White,
    val seekBarInactive: Color = Color.White.copy(alpha = 0.18f),
    val menuBackground: Color = Color(0xFF2E2A23),
    val raised: Color = Color(0xFF38332B),
    /** Text on [primary]: a pressed, focused or chosen control turns that colour. */
    val onPrimary: Color = Color(0xFF1B1812),
    val scrim: Color = Color.Black,
) {
    val soft: Color get() = primary.copy(alpha = 0.14f)
}

data class OverlayChapter(
    val title: String,
    val startMs: Long,
    val endMs: Long? = null,
)

/** A button of the player's row. On a phone too narrow for every word, the ones with [wordOnPhone] come first and keep theirs. */
@Immutable
class PlayerAction(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val tint: Color? = null,
    val wordOnPhone: Boolean = false,
    /** After the player's own buttons rather than before them. */
    val trailing: Boolean = false,
    /** Opens a list at the right edge, which on a phone has to come up under the thumb. */
    val opensPanel: Boolean = false,
    /** What is written on the button, when that is shorter than what it does. */
    val word: String = label,
    /** Written instead of [word] when the row is too narrow for everyone's. */
    val shortWord: String = word,
)

/** A line of the More menu: what it does, and how it stands now. */
@Immutable
class MoreItem(
    val key: String,
    val label: String,
    val value: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
)

@Immutable
class MenuToggle(val on: Boolean, val onChange: (Boolean) -> Unit)

@Immutable
class SubtitleTiming(val offsetMs: Long, val onChange: (Long) -> Unit)

@Immutable
class VolumeControl(val volume: Float, val muted: Boolean, val onVolume: (Float) -> Unit, val onMute: () -> Unit)

enum class PictureShape(val label: String) { Auto("Auto"), Fit("Fit"), Fill("Fill"), Stretch("Stretch") }

/** The line over the title: whose show it is and how long it has left. */
@Immutable
data class PlayerHeading(
    val logoUrl: String? = null,
    val name: String? = null,
    val note: String? = null,
    val recording: String? = null,
)

/**
 * What the bar spans when that is not the media: a programme, in clock times. Every figure is on
 * the player's own clock, so a programme that began before the tune starts below zero.
 */
@Immutable
data class BarRange(
    val startMs: Long,
    val endMs: Long,
    val startLabel: String,
    val endLabel: String,
    val seekableFromMs: Long = startMs,
    /** The live edge: nothing is ahead of it to seek to. */
    val liveMs: Long = endMs,
    val ticks: List<Long> = emptyList(),
    val seekable: Boolean = true,
) {
    val spanMs: Long get() = (endMs - startMs).coerceAtLeast(1)
    fun fraction(ms: Long): Float = ((ms - startMs).toFloat() / spanMs).coerceIn(0f, 1f)
    fun atFraction(fraction: Float): Long = startMs + (fraction * spanMs).toLong()
}

enum class PlayerMenu(val key: String) { Sound("sound"), Picture("picture"), Chapters("chapters"), More("more") }

/**
 * Whether the controls are up and which menu is open. The host holds it when it draws layers of
 * its own that have to know.
 */
@Stable
class PlayerControlsState {
    var visible by mutableStateOf(false)
        internal set
    var menu by mutableStateOf<PlayerMenu?>(null)
        internal set
    internal var interactions by mutableLongStateOf(0L)

    fun show() {
        visible = true
        interactions++
    }

    fun hide() {
        menu = null
        visible = false
    }

    fun closeMenu() {
        menu = null
        interactions++
    }

    fun toggle(menu: PlayerMenu) {
        this.menu = menu.takeIf { it != this.menu }
        show()
    }
}

/**
 * Supplies the host app's focus treatment for one control.
 *
 * The overlay lives in a module that cannot see the app's focus helpers, so every
 * control asks for its restorable focus identity and draws its own highlight.
 */
typealias ControlFocus = @Composable (key: String) -> Modifier
