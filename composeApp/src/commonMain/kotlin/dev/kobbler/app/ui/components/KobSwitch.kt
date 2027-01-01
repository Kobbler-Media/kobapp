package dev.kobbler.app.ui.components

import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import dev.kobbler.app.theme.KobappTheme

/** Shows a state; the row it stands in is what a press or a remote is on. */
@Composable
internal fun KobSwitch(checked: Boolean) {
    val colors = KobappTheme.colors
    Switch(
        checked = checked,
        onCheckedChange = null,
        colors = SwitchDefaults.colors(
            checkedTrackColor = colors.action,
            checkedThumbColor = colors.onAction,
            uncheckedTrackColor = colors.elev3,
            uncheckedThumbColor = colors.textMd,
            uncheckedBorderColor = colors.line,
        ),
    )
}
