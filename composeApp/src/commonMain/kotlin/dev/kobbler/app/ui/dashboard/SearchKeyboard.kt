package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.placeCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.tvAutoGlow
import dev.kobbler.kobfocus.focusKey

internal const val SearchKeyboardTag = "search-keyboard"
internal const val FirstSearchKey = "key.a"

private val Letters = ("abcdefghijklmnopqrstuvwxyz" + "1234567890").toList().chunked(6)
private val KeyShape = RoundedCornerShape(8.dp)

/** The keys a remote walks over to type, beside the results they bring. [onSystemKeyboard] opens the TV's own, for a phone to type on. */
@Composable
internal fun SearchKeyboard(query: TextFieldState, onSystemKeyboard: () -> Unit, onVoice: (() -> Unit)?, modifier: Modifier = Modifier) {
    Column(modifier.testTag(SearchKeyboardTag), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Letters.forEach { row ->
            KeyRow { row.forEach { letter -> SearchKeyCap("$letter") { query.type(letter) } } }
        }
        KeyRow {
            SearchKeyCap("Space") { query.type(' ') }
            SearchKeyCap("Delete") { query.deleteLast() }
            SearchKeyCap("Clear") { query.clearText() }
        }
        KeyRow {
            if (onVoice != null) SearchKeyCap("Voice", onClick = onVoice)
            SearchKeyCap("TV keyboard", onClick = onSystemKeyboard)
        }
    }
}

/** Keys from a keyboard, or a remote's numbers, type wherever the focus is. */
internal fun TextFieldState.typeFrom(event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isMetaPressed) return false
    if (event.key == Key.Backspace) return deleteLast()
    val typed = if (event.key == Key.Spacebar) ' ' else event.utf16CodePoint.takeIf { it in 1..0xFFFF }?.toChar()?.takeIf { it.isLetterOrDigit() }
    type(typed ?: return false)
    return true
}

private fun TextFieldState.type(letter: Char) {
    if (letter == ' ' && (text.isEmpty() || text.last() == ' ')) return
    edit {
        append(letter)
        placeCursorAtEnd()
    }
}

private fun TextFieldState.deleteLast(): Boolean {
    if (text.isEmpty()) return false
    edit {
        replace(length - 1, length, "")
        placeCursorAtEnd()
    }
    return true
}

@Composable
private fun KeyRow(keys: @Composable RowScope.() -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(4.dp), content = keys)

@Composable
private fun RowScope.SearchKeyCap(label: String, onClick: () -> Unit) {
    val colors = KobappTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .weight(1f)
            .focusKey("key.$label", entryEligible = false)
            .tvAutoGlow(cornerRadiusDp = 8f, scale = TvFocusScale.Subtle)
            .clip(KeyShape)
            .background(colors.elev2)
            .clickable(onClick = onClick)
            .height(34.dp),
    ) {
        Text(label, style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = colors.textHi, maxLines = 1)
    }
}
