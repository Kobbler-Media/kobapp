package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.rememberVoiceInputLauncher
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobBackButton
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvAutoGlow
import dev.kobbler.app.ui.components.tvFocusGlow
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

internal const val SearchFieldTag = "search-field"

@Composable
internal fun SearchBar(query: TextFieldState, placeholder: String, onTyped: () -> Unit, onSubmit: () -> Unit, onDismiss: () -> Unit, phone: Boolean, field: Modifier) {
    val colors = KobappTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusKeyGroup("searchbar")
            .padding(vertical = if (phone) 8.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (phone) 8.dp else 12.dp),
    ) {
        KobBackButton(onDismiss, modifier = Modifier.focusKey("back"))
        SearchField(query, placeholder, onTyped, onSubmit, Modifier.weight(1f), field, phone) {
            if (query.text.isNotEmpty()) IconBubble(Lucide.X, { query.clearText() }, colors.textLo, key = "clear", size = 28.dp)
        }
        if (phone) {
            val voice = rememberVoiceInputLauncher { spoken ->
                query.setTextAndPlaceCursorAtEnd(spoken)
                onSubmit()
            }
            if (voice?.isAvailable == true) IconBubble(Lucide.Mic, voice::start, colors.textHi, key = "voice", accentTint = colors.accHome)
        } else {
            Text(
                "Esc",
                style = KobappTheme.type.bodySm,
                color = colors.textLo,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .border(1.dp, colors.line, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
internal fun SearchField(
    query: TextFieldState,
    placeholder: String,
    onTyped: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier,
    field: Modifier,
    phone: Boolean = false,
    enabled: Boolean = true,
    trailing: @Composable () -> Unit = {},
) {
    val colors = KobappTheme.colors
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = rememberTvFocusState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .heightIn(min = if (phone) 40.dp else 48.dp)
            .then(if (phone) Modifier else Modifier.tvFocusGlow(focus, cornerRadiusDp = 999f, scale = 1f))
            .clip(KobappTheme.shapes.pill)
            .background(colors.elev2)
            .border(1.dp, colors.lineSoft, KobappTheme.shapes.pill)
            .padding(horizontal = 14.dp),
    ) {
        Icon(Lucide.Search, contentDescription = null, tint = colors.textLo, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.text.isEmpty()) {
                Text(placeholder, style = KobappTheme.type.bodySm, color = colors.textLo, softWrap = false, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                state = query,
                enabled = enabled,
                inputTransformation = remember(onTyped) { InputTransformation { if (changes.changeCount > 0) onTyped() } },
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = KobappTheme.type.body.copy(color = colors.textHi),
                cursorBrush = SolidColor(colors.accHome),
                // A single-line text field consumes DPAD down, which would
                // otherwise trap the remote in the query box.
                modifier = field
                    .fillMaxWidth()
                    .testTag(SearchFieldTag)
                    .onFocusChanged { focus.isFocused = it.isFocused }
                    .onPreviewKeyEvent { event ->
                        event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown && focusManager.moveFocus(FocusDirection.Down)
                    },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                // The TV IME's tick only dismisses if something actually handles the action.
                onKeyboardAction = {
                    onSubmit()
                    keyboard?.hide()
                },
            )
        }
        trailing()
    }
}

@Composable
private fun IconBubble(
    icon: ImageVector,
    onClick: () -> Unit,
    tint: Color,
    key: String,
    size: Dp = 36.dp,
    accentTint: Color? = null,
) {
    val colors = KobappTheme.colors
    Box(
        modifier = Modifier
            .size(size)
            .focusKey(key)
            .tvAutoGlow(cornerRadiusDp = size.value / 2f, scale = 1f)
            .clip(CircleShape)
            .background(if (accentTint != null) lerp(colors.elev2, accentTint, 0.18f) else colors.elev2)
            .border(1.dp, if (accentTint != null) lerp(Color.Transparent, accentTint, 0.4f) else colors.lineSoft, CircleShape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = accentTint ?: tint, modifier = Modifier.size(size * 0.5f))
    }
}
