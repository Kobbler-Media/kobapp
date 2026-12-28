package dev.kobbler.app.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay30
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.tvAutoGlow
import dev.kobbler.app.ui.player.audiobook.AUDIOBOOK_SKIP_BACK_MS
import dev.kobbler.app.ui.player.audiobook.AUDIOBOOK_SKIP_FORWARD_MS
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import dev.kobbler.kobplayer.Player
import dev.kobbler.kobplayer.PlayerState
import dev.kobbler.app.ui.components.controlledSliderState

@Composable
internal fun ListenAlongBar(player: Player?, theme: ReaderTheme, entryFocus: FocusRequester, onStop: () -> Unit) {
    if (player == null) return
    val spState by player.state.collectAsState()
    val spMs by player.currentMs.collectAsState()
    val spDur by player.durationMs.collectAsState()
    val spSpeed by player.playbackSpeed.collectAsState()

    Row(
        modifier = Modifier
            .focusKeyGroup("listenalong")
            .fillMaxWidth()
            .background(theme.backgroundColor)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Headphones, null, tint = theme.linkColor, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        BarButton("skipback", Icons.Outlined.Replay30, "Back 30s", theme) {
            player.seekTo((spMs - AUDIOBOOK_SKIP_BACK_MS).coerceAtLeast(0))
        }
        BarButton(
            "playpause",
            if (spState == PlayerState.PLAYING) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
            "Play/Pause", theme, focusRequester = entryFocus,
        ) { player.togglePlayPause() }
        BarButton("skipforward", Icons.Outlined.Forward10, "Forward 10s", theme) {
            if (spDur > 0) player.seekTo((spMs + AUDIOBOOK_SKIP_FORWARD_MS).coerceAtMost(spDur))
        }
        Slider(
            state = controlledSliderState(if (spDur > 0) spMs.toFloat() / spDur else 0f),
            onValueChange = { player.seekTo((it * spDur).toLong()) },
            // A focused slider keeps Left and Right for itself, cutting off the buttons past it.
            modifier = Modifier.weight(1f).height(24.dp).focusProperties { canFocus = false },
            colors = SliderDefaults.colors(thumbColor = theme.linkColor, activeTrackColor = theme.linkColor),
        )
        Box(
            Modifier
                .focusKey("speed")
                .width(48.dp)
                .tvAutoGlow(cornerRadiusDp = 6f, scale = 1.03f)
                .clickable {
                    val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
                    val nextIdx = (speeds.indexOf(spSpeed) + 1) % speeds.size
                    player.setPlaybackSpeed(speeds[nextIdx])
                }
                .padding(PaddingValues(horizontal = 4.dp, vertical = 6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text("${spSpeed}x", style = KobappTheme.type.caption.copy(color = theme.textColor))
        }
        BarButton("stop", Icons.Outlined.Close, "Stop", theme, onClick = onStop)
    }
}

@Composable
private fun BarButton(
    key: String,
    icon: ImageVector,
    label: String,
    theme: ReaderTheme,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onClick: () -> Unit,
) {
    // Not an IconButton: that is 48dp whatever size it is given, so its ring covered the buttons beside it.
    Box(
        Modifier
            .focusKey(key, focusRequester = focusRequester)
            .padding(horizontal = 2.dp)
            .size(32.dp)
            .tvAutoGlow(cornerRadiusDp = 999f, scale = 1.08f)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = theme.textColor, modifier = Modifier.size(20.dp))
    }
}
