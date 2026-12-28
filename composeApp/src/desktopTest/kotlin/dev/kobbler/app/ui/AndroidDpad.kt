package dev.kobbler.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.kobbler.kobfocus.arrowsMoveFocus

/** Desktop leaves an unconsumed arrow alone; Android turns it into a focus move. */
@Composable
internal fun AndroidDpad(content: @Composable () -> Unit) = Box(Modifier.arrowsMoveFocus()) { content() }
