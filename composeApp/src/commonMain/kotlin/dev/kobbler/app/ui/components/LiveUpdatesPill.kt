package dev.kobbler.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.safeTopPadding
import dev.kobbler.kobfocus.arrowsMoveFocus

internal const val LiveUpdatesPausedText = "Live updates paused, reconnecting"

/** Sits above the page rather than over it, so Up from the page's top row lands on Retry. */
@Composable
fun LiveUpdatesPill(paused: Boolean, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(paused) {
        if (!paused && focused) focusManager.moveFocus(FocusDirection.Down)
    }
    AnimatedVisibility(
        visible = paused,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier.onFocusChanged { focused = it.hasFocus }.arrowsMoveFocus(),
    ) {
        Box(Modifier.fillMaxWidth().safeTopPadding().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .clip(KobappTheme.shapes.pill)
                    .background(colors.elev2)
                    .border(1.dp, colors.line, KobappTheme.shapes.pill)
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            ) {
                Icon(Icons.Outlined.CloudOff, contentDescription = null, tint = colors.warn, modifier = Modifier.size(16.dp))
                Text(LiveUpdatesPausedText, style = KobappTheme.type.bodySm, color = colors.textHi)
                KobButton("Retry", onClick = onRetry, style = KobButtonStyle.Ghost, cornerRadiusDp = 999f)
            }
        }
    }
}
