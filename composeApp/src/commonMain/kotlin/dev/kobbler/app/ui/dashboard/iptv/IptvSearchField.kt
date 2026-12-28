package dev.kobbler.app.ui.dashboard.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvFocusGlow
import dev.kobbler.app.ui.dashboard.livetv.PanelIcon
import dev.kobbler.kobfocus.focusKey

internal const val IptvSearchPlaceholder = "Search a team, show or channel"

@Composable
internal fun IptvSearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    val focusManager = LocalFocusManager.current
    val style = KobappTheme.type.body.copy(color = colors.textHi)
    val fieldFocus = rememberTvFocusState()
    val phone = LocalFormFactor.current == FormFactor.Phone
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth().height(48.dp)
            .then(if (phone) Modifier else Modifier.tvFocusGlow(fieldFocus, cornerRadiusDp = 999f, scale = 1f))
            .background(colors.elev2, KobappTheme.shapes.pill).padding(start = 18.dp),
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.textLo, modifier = Modifier.size(20.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(IptvSearchPlaceholder, style = style, color = colors.textLo, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = style,
                cursorBrush = SolidColor(colors.accIptv),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth()
                    // On a touchscreen a field is all that takes focus, so a page handing it out would raise the keyboard.
                    .then(if (phone) Modifier else Modifier.focusKey("iptvsearch", entryEligible = false))
                    .onFocusChanged { fieldFocus.isFocused = it.isFocused }
                    .semantics { contentDescription = "Search IPTV" },
            )
        }
        if (query.isNotEmpty()) PanelIcon(Icons.Outlined.Close, "Clear search", colors.textMd, "clear") { onQuery("") }
    }
}
