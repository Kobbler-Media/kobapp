package dev.kobbler.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.focusKey

/** Scrolls when the choices outgrow the dialog, without cutting the focus ring off at its ends. */
@Composable
fun ChoiceList(content: @Composable ColumnScope.() -> Unit) = FocusEdgeSlack {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(vertical = FocusRingRoom),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

/** One option in a pick-one dialog: D-pad focusable, ticked when it is the current choice. */
@Composable
fun ChoiceRow(
    label: String,
    detail: String?,
    selected: Boolean,
    accent: Color,
    focusKeyName: String,
    onClick: () -> Unit,
    preferredEntry: Boolean = false,
    icon: ImageVector? = null,
) {
    val colors = KobappTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .focusKey(focusKeyName, preferredEntry = preferredEntry)
            .tvAutoGlow(cornerRadiusDp = 10f, scale = TvFocusScale.None)
            .clip(RoundedCornerShape(10.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = KobappTheme.dimens.minTouchTarget)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (selected) accent else colors.textMd, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                label,
                color = if (selected) accent else colors.textHi,
                style = KobappTheme.type.body.copy(fontWeight = FontWeight.SemiBold),
            )
            if (detail != null) {
                Text(detail, color = colors.textLo, style = KobappTheme.type.caption)
            }
        }
        if (selected) {
            Icon(Icons.Outlined.Check, "Selected", tint = accent, modifier = Modifier.size(18.dp))
        }
    }
}
