package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.kobbler.app.ui.components.SheetWindow

@Composable
internal fun GuideDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    SheetWindow(onDismiss) { Column(Modifier.verticalScroll(rememberScrollState()), content = content) }
