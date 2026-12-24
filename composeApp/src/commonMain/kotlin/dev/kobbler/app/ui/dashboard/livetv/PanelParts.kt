package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvClickable
import dev.kobbler.app.ui.components.tvFocusGlow
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

@Composable
internal fun PanelArt(url: String?) {
    if (url == null) return
    AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
}

@Composable
internal fun PanelBody(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
internal fun PanelTitle(text: String) {
    Text(text, style = KobappTheme.type.h2, color = KobappTheme.colors.textHi, maxLines = 3, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun PanelText(text: String, color: Color = KobappTheme.colors.textMd) {
    if (text.isNotEmpty()) Text(text, style = KobappTheme.type.bodySm, color = color)
}

@Composable
internal fun PanelActions(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(top = 6.dp).focusKeyGroup("actions"),
    ) { content() }
}

@Composable
internal fun PanelButton(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    icon: ImageVector? = null,
    tint: Color? = null,
    enabled: Boolean = true,
    chrome: Boolean = false,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    KobButton(
        text = text,
        onClick = onClick,
        style = if (primary) KobButtonStyle.Accent else KobButtonStyle.Default,
        accent = KobappTheme.colors.action,
        enabled = enabled,
        cornerRadiusDp = 999f,
        leading = icon?.let { { Icon(it, contentDescription = null, tint = tint ?: LocalContentColor.current, modifier = Modifier.size(16.dp)) } },
        modifier = modifier
            .focusKey(text, entryEligible = !chrome)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
    )
}

@Composable
internal fun PanelIcon(icon: ImageVector, label: String, tint: Color, focusKey: String, onClick: () -> Unit) {
    val focus = rememberTvFocusState()
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(KobappTheme.dimens.minTouchTarget)
            .focusKey(focusKey, entryEligible = false)
            .tvFocusGlow(focus, cornerRadiusDp = 999f, scale = TvFocusScale.None)
            .clip(CircleShape)
            .tvClickable(focus, onClick),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
    }
}
