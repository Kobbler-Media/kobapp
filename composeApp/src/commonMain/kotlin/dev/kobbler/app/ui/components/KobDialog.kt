package dev.kobbler.app.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.FocusScope
import dev.kobbler.kobfocus.LocalFocusScope

/** Opens on the [focusKey][dev.kobbler.kobfocus.focusKey] marked `preferredEntry`, or else on the first one. */
@Composable
internal fun KobDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = KobappTheme.colors
    // Its own memory: the page's must still name the control this was opened from.
    val focusScope = remember { FocusScope() }
    LaunchedEffect(focusScope) { focusScope.focusFirst() }
    CompositionLocalProvider(LocalFocusScope provides focusScope) {
        AlertDialog(
            onDismissRequest = onDismiss,
            modifier = Modifier.dialogKeys(onDismiss),
            icon = icon,
            title = { Text(title, color = colors.textHi, style = KobappTheme.type.h3, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = content,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            containerColor = colors.elev1,
            titleContentColor = colors.textHi,
            textContentColor = colors.textMd,
        )
    }
}
