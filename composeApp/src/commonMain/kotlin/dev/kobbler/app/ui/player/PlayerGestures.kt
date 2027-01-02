package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.kobbler.app.platform.PlaybackLifecycle
import dev.kobbler.app.platform.Settings
import dev.kobbler.kobplayer.Player
import dev.kobbler.kobplayer.ui.SideGestureConfig
import dev.kobbler.kobplayer.ui.VolumeControl
import kotlinx.coroutines.delay

private const val HintCountKey = "player.gesture_hint_count"
private const val HintsShown = 3
private const val HintMs = 1_700L

private const val BrightnessSettleMs = 500L

/** The phone's drags on the picture. The screen opens as [PlayerBrightness] says, and a drag holds while the player is up. */
@Composable
internal fun rememberPhoneGestures(player: Player, onSwipeChannel: ((next: Boolean) -> Unit)?): SideGestureConfig {
    val brightness = remember { playerBrightnessSetting() }
    var heldBrightness by remember { mutableStateOf(brightness.opensAt()) }
    DisposableEffect(Unit) {
        heldBrightness?.let(PlaybackLifecycle::setBrightnessLock)
        onDispose {
            heldBrightness?.let(brightness::keep)
            PlaybackLifecycle.setBrightnessLock(-1f)
        }
    }
    LaunchedEffect(heldBrightness) {
        delay(BrightnessSettleMs)
        heldBrightness?.let(brightness::keep)
    }
    val shown = remember { Settings.getString(HintCountKey)?.toIntOrNull() ?: 0 }
    var hint by remember { mutableStateOf(shown < HintsShown) }
    LaunchedEffect(Unit) {
        if (hint) {
            Settings.putString(HintCountKey, (shown + 1).toString())
            delay(HintMs)
            hint = false
        }
    }
    val volume by player.volume.collectAsState()
    return SideGestureConfig(
        brightness = { heldBrightness ?: PlaybackLifecycle.screenBrightness() },
        onBrightnessChange = {
            heldBrightness = it
            PlaybackLifecycle.setBrightnessLock(it)
        },
        volume = volume,
        maxVolume = player.maxVolume,
        onVolumeChange = { player.setVolume(it) },
        showHint = hint,
        onSwipeChannel = onSwipeChannel,
    )
}

/** The level to come back to outlives a mute, so M twice is where it started. */
@Composable
internal fun rememberVolumeControl(player: Player): VolumeControl {
    val volume by player.volume.collectAsState()
    var before by remember { mutableFloatStateOf(1f) }
    return VolumeControl(
        volume = volume,
        muted = volume == 0f,
        onVolume = { player.setVolume(it) },
        onMute = {
            if (volume > 0f) {
                before = volume
                player.setVolume(0f)
            } else player.setVolume(before)
        },
    )
}
